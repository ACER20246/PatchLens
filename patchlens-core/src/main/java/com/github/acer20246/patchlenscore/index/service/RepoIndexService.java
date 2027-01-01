package com.github.acer20246.patchlenscore.index.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.acer20246.patchlenscore.ast.model.AstParserResult;
import com.github.acer20246.patchlenscore.ast.parser.CodeAstParser;
import com.github.acer20246.patchlenscore.git.model.ChangedFile;
import com.github.acer20246.patchlenscore.git.model.GitSyncResult;
import com.github.acer20246.patchlenscore.index.mapper.CodeChunkMapper;
import com.github.acer20246.patchlenscore.index.mapper.CodeSymbolRefMapper;
import entity.CodeChunk;
import entity.CodeSymbolRef;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class RepoIndexService {

    //设置最大拉取大小为200KB，避免拉取过大的数据导致内存溢出
    private static final int MAX_FETCH_SIZE = 200*1024;
    private static final int INSERT_BATCH_SIZE = 500;

    private final CodeChunkMapper codeChunkMapper;
    private final CodeSymbolRefMapper codeSymbolRefMapper;
    private final List<CodeAstParser> parsers;

    @Value("${patchlens.embedding.model:UNASSIGNED}")
    private String embeddingModel;


    /**
     * 索引仓库方法，根据同步结果进行索引操作。
     *
     * @param repoId 仓库 ID
     * @param result Git 同步结果
     * @throws UncheckedIOException 如果读取 Git 文件失败
     */
    @Transactional
    public void index(Long repoId, GitSyncResult result) {
        if(!result.fullSync() && result.changedFiles().isEmpty()) {
            return;
        }
        try(Git git= Git.open(result.repoDir().toFile());
            RevWalk commits = new RevWalk(git.getRepository())) {
            // 进行索引操作
            var repo = git.getRepository();
            // 获取最新提交的树对象
            var headTree = commits.parseCommit(ObjectId.fromString(result.headSha())).getTree();

            if(result.fullSync()){
                // 全量同步，删除旧索引
                codeSymbolRefMapper.delete(Wrappers.<CodeSymbolRef>lambdaQuery()
                        .eq(CodeSymbolRef::getRepoId, repoId));
                codeChunkMapper.delete(Wrappers.<CodeChunk>lambdaQuery()
                        .eq(CodeChunk::getRepoId, repoId));
            } else {
                // 不同变更的新旧路径可能重叠，先清理所有受影响的路径，再写入新索引。
                Set<String> affectedPaths = new LinkedHashSet<>();
                for (ChangedFile changedFile : result.changedFiles()) {
                    if (changedFile.oldPath() != null) {
                        affectedPaths.add(changedFile.oldPath());
                    }
                    if (changedFile.newPath() != null) {
                        affectedPaths.add(changedFile.newPath());
                    }
                }
                for (String path : affectedPaths) {
                    deleteFileIndex(repoId, path);
                }
            }
            // 遍历变更文件，解析并索引
            for (ChangedFile changedFile : result.changedFiles()) {
                String path = changedFile.newPath();
                if(path==null || isGenerated(path)) {
                    continue;
                }
                // 查找支持该文件类型的解析器
                var parser = parsers.stream().filter(candidate -> candidate.isSupported(path)).findFirst();
                if(parser.isEmpty()){
                    continue;
                }
                // 解析文件内容并索引
                try(TreeWalk file = TreeWalk.forPath(repo,path,headTree)){
                    if(file==null){
                        throw new IOException("文件 " + path + " 在最新提交中不存在");
                    }
                    FileMode fileMode = file.getFileMode(0);
                    // 只索引普通文件和可执行文件，跳过目录、符号链接等
                    if(fileMode!=FileMode.REGULAR_FILE && fileMode!=FileMode.EXECUTABLE_FILE){
                        log.warn("文件 {} 不是普通文件或可执行文件，跳过索引",path);
                        continue;
                    }
                    // 检查文件大小，避免拉取过大的文件
                    ObjectLoader blob = repo.open(file.getObjectId(0), Constants.OBJ_BLOB);
                    if(blob.getSize()>MAX_FETCH_SIZE){
                        log.warn("文件 {} 大小超过 {} KB，跳过索引",path,MAX_FETCH_SIZE/1024);
                        continue;
                    }
                    byte[] content = blob.getBytes(MAX_FETCH_SIZE);
                    // 检查文件是否为二进制文件，避免索引二进制文件
                    if(!RawText.isBinary(content)){
                        // 解析文件内容并索引
                        var parsed = parser.get().parse(path, new String(content, StandardCharsets.UTF_8));
                        insertParsed(repoId, path, parsed);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("读取仓库索引文件失败，repoId=" + repoId, e);
        }
    }

    /**
     * 删除指定文件的索引数据，包括符号引用和代码切片。
     * @param repoId 仓库ID
     * @param path 文件路径
     */
    private void deleteFileIndex(Long repoId, String path) {
        codeSymbolRefMapper.delete(Wrappers.<CodeSymbolRef>lambdaQuery()
                .eq(CodeSymbolRef::getRepoId, repoId)
                .eq(CodeSymbolRef::getFilePath, path));
        codeChunkMapper.delete(Wrappers.<CodeChunk>lambdaQuery()
                .eq(CodeChunk::getRepoId, repoId)
                .eq(CodeChunk::getFilePath, path));
    }

    /**
     * 插入解析后的符号引用和代码切片数据到数据库。
     * @param repoId 仓库ID
     * @param path 文件路径
     * @param parsed 解析结果
     */
    private void insertParsed(Long repoId, String path, AstParserResult parsed) {
        parsed.codeChunks().forEach(chunk -> {
            chunk.setRepoId(repoId);
            chunk.setFilePath(path);
            chunk.setContentHash(contentHash(chunk.getContent()));
            chunk.setEmbeddingModel(embeddingModel);
        });
        parsed.codeSymbolRefs().forEach(ref -> {
            ref.setRepoId(repoId);
            ref.setFilePath(path);
        });
        insertInBatches(parsed.codeChunks(), codeChunkMapper::insertRows);
        insertInBatches(parsed.codeSymbolRefs(), codeSymbolRefMapper::insertRows);
    }

    /**
     * 计算代码分块内容的 SHA-256 哈希值，用于快速去重。
     * @param content 代码分块内容
     * @return SHA-256 哈希值的十六进制字符串
     */
    private static String contentHash(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("无法计算代码分块的 SHA-256", e);
        }
    }

    /**
     * 将数据分批插入数据库，避免一次性插入过多数据导致性能问题。
     * @param rows 待插入的数据列表
     * @param insert 插入方法
     * @param <T> 数据类型
     */
    private <T> void insertInBatches(List<T> rows, Consumer<List<T>> insert) {
        for (int start = 0; start < rows.size(); start += INSERT_BATCH_SIZE) {
            int end = Math.min(start + INSERT_BATCH_SIZE, rows.size());
            insert.accept(rows.subList(start, end));
        }
    }

    /**
     * 判断给定路径是否为生成文件或目录，例如以 "." 开头的隐藏文件或 "node_modules" 目录。
     * @param path 文件路径
     * @return 如果是生成文件或目录返回 true，否则返回 false
     */
    private boolean isGenerated(String path) {
        return Arrays.stream(path.split("/"))
                .anyMatch(segment -> segment.startsWith(".") || segment.equals("node_modules")
                || segment.equals("build") || segment.equals("target"));
    }

}
