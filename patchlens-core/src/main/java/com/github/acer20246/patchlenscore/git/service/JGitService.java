package com.github.acer20246.patchlenscore.git.service;

import com.github.acer20246.patchlenscore.git.model.ChangedFile;
import com.github.acer20246.patchlenscore.git.model.FileChangeType;
import com.github.acer20246.patchlenscore.git.model.GitSyncResult;
import entity.Repository;
import enums.Platform;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.ResetCommand;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.AbstractTreeIterator;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;
import org.eclipse.jgit.treewalk.EmptyTreeIterator;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.util.io.DisabledOutputStream;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * JGitService 提供了与 Git 仓库交互的服务，包括仓库同步和差异分析功能。
 */
@Slf4j
@Service
public class JGitService {

    @Value("${patchlens.git.base-dir}")
    private String LOCAL_REPO_BASE_PATH;
    @Value("${patchlens.git.timeout-seconds:120}")
    private int timeoutSeconds;

    /**
     * 同步仓库并分析差异
     * @param repository 仓库信息
     * @param force 是否忽略上次索引的提交并全量扫描
     * @return 同步结果
     * @throws IllegalStateException 如果操作失败
     */
    public GitSyncResult syncAndDiff(Repository repository, boolean force) throws IllegalStateException {
        //1. 同步仓库
        log.info("开始同步仓库: {}", repository);
        validateRepository(repository);
        Path localRepoPath = getLocalRepoPath(repository);
        String remoteRepoUrl = getRemoteRepoUrl(repository);
        boolean hasLocalRepo = Files.isDirectory(localRepoPath.resolve(".git"));
        try(Git  git = hasLocalRepo ? openAndFetch(localRepoPath) : cloneRepository(remoteRepoUrl, localRepoPath)) {
            org.eclipse.jgit.lib.Repository jGitRepo = git.getRepository();
            //如果 force 为 true，则忽略上次索引的提交，直接全量扫描
            String lastSha = force ? null : repository.getLastIndexedSha();
            String headSha = resolveDefaultHeadSha(git);
            // 情况 1：无需更新（lastSha 与 headSha 一致）
            if (lastSha != null && lastSha.equals(headSha)) {
                log.info("仓库 {} 无新提交 (headSha={})，跳过 Diff", repository.getId(), headSha);
                return new GitSyncResult(localRepoPath, lastSha, headSha, false, List.of());
            }
            ObjectId headCommitId = jGitRepo.resolve(headSha + "^{commit}");
            ObjectId baseCommitId = resolveExistingCommit(jGitRepo, lastSha);
            // 情况 2：有新提交，执行差异分析
            if (baseCommitId != null) {
                List<ChangedFile> changedFiles = computeDiff(jGitRepo, baseCommitId, headCommitId);
                log.info("仓库 {} 增量同步完成: {}..{}，变更文件数={}",
                        repository.getId(), lastSha, headSha, changedFiles.size());
                return new GitSyncResult(localRepoPath, lastSha, headSha, false, changedFiles);
            }
            // 情况 3：全量扫描（首次索引 lastSha == null，或远程强推导致本地找不到 lastSha）
            List<ChangedFile> allFiles = computeDiff(jGitRepo, null, headCommitId);
            log.info("仓库 {} 全量同步完成: headSha={}，文件数={}",
                    repository.getId(), headSha, allFiles.size());
            return new GitSyncResult(localRepoPath, null, headSha, true, allFiles);
        } catch (Exception e) {
            throw new IllegalStateException("Git同步仓库失败: " + repository, e);
        }
    }

    /**
     * 根据仓库信息获取本地仓库路径
     * @param  repository 仓库信息
     * @return 本地仓库路径
     */
    private Path getLocalRepoPath(Repository repository) {
        // 根据仓库信息生成本地仓库路径
        return Path.of(LOCAL_REPO_BASE_PATH, String.valueOf(repository.getId()))
                .toAbsolutePath()
                .normalize();
    }

    /**
     * 根据仓库信息生成远程仓库 URL
     * @param repository 仓库信息
     * @return 远程仓库 URL
     */
    private String getRemoteRepoUrl(Repository repository) {
        // 根据仓库信息生成远程仓库 URL
        Platform platform = repository.getPlatform(); // 假设 Repository 有一个字段 platform，表示仓库托管平台，如 GitHub、GitLab 等
        if(Platform.GITHUB.equals(platform)) {
            return "https://github.com/" + repository.getOwner() + "/" + repository.getName() + ".git";
        } else {
            return "https://gitee.com/" + repository.getOwner() + "/" + repository.getName() + ".git";
        }
    }

    /**
     * 验证仓库信息的完整性
     * @param repository 仓库信息
     */
    private void validateRepository(Repository repository) {
        if(repository == null) {
            throw new IllegalArgumentException("仓库信息不能为空");
        }
        if(repository.getId() == null) {
            throw new IllegalArgumentException("仓库ID不能为空");
        }
        if(repository.getOwner() == null || repository.getOwner().isEmpty()) {
            throw new IllegalArgumentException("仓库所有者不能为空");
        }
        if(repository.getName() == null || repository.getName().isEmpty()) {
            throw new IllegalArgumentException("仓库名称不能为空");
        }
        if(repository.getPlatform() == null) {
            throw new IllegalArgumentException("仓库平台不能为空");
        }
    }

    /**
     * 打开本地仓库并执行 clone 操作
     * @param localPath 本地仓库路径
     * @return Git 对象
     * @throws IOException 如果打开仓库失败
     */
    private Git cloneRepository(String remoteUrl, Path localPath) throws IOException {
        // 清理残缺的本地仓库目录（如果存在）
        if(Files.exists(localPath)) {
            log.warn("检测到无 .git 的残缺目录，清理后重新克隆: {}", localPath);
            FileSystemUtils.deleteRecursively(localPath);
        }
        // 创建本地仓库父目录
        Files.createDirectories(localPath.getParent());
        // 这里可以使用 JGit 的 CloneCommand 来实现
        try{
            return Git.cloneRepository()
                    .setURI(remoteUrl)
                    .setDirectory(localPath.toFile())
                    .setTimeout(timeoutSeconds)
                    .call();
        } catch (Exception e) {
            FileSystemUtils.deleteRecursively(localPath); // 克隆失败时清理残缺目录
            throw new IOException("克隆仓库失败: " + remoteUrl, e);
        }
    }

    /**
     * 打开本地仓库并执行 fetch 操作
     * @param localRepoPath 本地仓库路径
     * @return Git 对象
     * @throws IOException 如果打开仓库失败
     */
    private Git openAndFetch(Path localRepoPath) throws IOException {
        Git git = null;
        try {
            git = Git.open(localRepoPath.toFile());
            git.fetch().setRemote("origin").setRemoveDeletedRefs(true).setTimeout(timeoutSeconds).call();

            //解析远程仓库的最新提交 SHA
            String headSha = resolveDefaultHeadSha(git);
            //重置本地仓库到远程最新提交
            git.reset().setMode(ResetCommand.ResetType.HARD).setRef(headSha).call();
            return git;
        } catch (Exception e) {
            if(git != null) {
                git.close();
            }
            throw new IOException("打开或拉取仓库失败: " + localRepoPath, e);
        }
    }

    /**
     * 解析远程仓库的默认 HEAD 提交 SHA
     * @param git Git 对象
     * @return 默认 HEAD 提交 SHA
     * @throws Exception 如果解析失败
     */
    private String resolveDefaultHeadSha(Git git) throws Exception {
        org.eclipse.jgit.lib.Repository jGitRepo = git.getRepository();
        String[] candidateRefs = {
                "refs/remotes/origin/HEAD",
                "refs/remotes/origin/main",
                "refs/remotes/origin/master",
                "HEAD"
        };
        for (String ref : candidateRefs) {
            //获取远程仓库的默认 HEAD 提交 SHA
            ObjectId id = jGitRepo.resolve(ref + "^{commit}");
            if (id != null) {
                return id.getName();
            }
        }
        throw new IllegalStateException("无法解析远程仓库的默认 HEAD 提交 SHA");
    }

    /**
     * 解析本地仓库中已存在的提交 SHA
     * @param jGitRepo JGit 仓库对象
     * @param lastSha 上次索引的提交 SHA
     * @return 已存在的提交 SHA 对象，如果不存在则返回 null
     */
    private ObjectId resolveExistingCommit(org.eclipse.jgit.lib.Repository jGitRepo, String lastSha) {
        if(lastSha == null) {
            return null;
        }
        try (RevWalk revWalk = new RevWalk(jGitRepo)){
            // 使用 RevWalk 检查提交是否存在于仓库中
            ObjectId id = ObjectId.fromString(lastSha);
            revWalk.parseCommit(id); // 如果提交不存在，会抛出异常
            return id;
        } catch (Exception e) {
            log.error("解析本地仓库中已存在的提交 SHA 失败: {}", lastSha, e);
            return null;
        }
    }

    /**
     * 计算两个提交之间的差异文件列表
     * @param jGitRepo JGit 仓库对象
     * @param baseCommitId 基础提交 ID（可以为 null，表示全量扫描）
     * @param headCommitId 最新提交 ID
     * @return 差异文件列表
     */
    private List<ChangedFile> computeDiff(org.eclipse.jgit.lib.Repository jGitRepo, ObjectId baseCommitId, ObjectId headCommitId) {
        // 实现差异文件计算逻辑
        try(RevWalk revWalk = new RevWalk(jGitRepo);
            ObjectReader reader = jGitRepo.newObjectReader();
            DiffFormatter diffFormatter = new DiffFormatter(DisabledOutputStream.INSTANCE)){

            RevCommit headCommit = revWalk.parseCommit(headCommitId);
            CanonicalTreeParser headTreeIter = new CanonicalTreeParser(null, reader, headCommit.getTree().getId());

            AbstractTreeIterator baseTreeIter = null;
            if (baseCommitId == null) {
                baseTreeIter = new EmptyTreeIterator();
            }else {
                RevCommit baseCommit = revWalk.parseCommit(baseCommitId);
                baseTreeIter = new CanonicalTreeParser(null, reader, baseCommit.getTree().getId());
            }
            diffFormatter.setRepository(jGitRepo);
            diffFormatter.setDetectRenames(true);
            List<ChangedFile> result = new ArrayList<>();
            List<DiffEntry> diffs = diffFormatter.scan(baseTreeIter, headTreeIter);
            // 将 DiffEntry 转换为 ChangedFile
            for(DiffEntry diff : diffs) {
                ChangedFile changedFile = switch (diff.getChangeType()) {
                    case ADD, COPY -> new ChangedFile(null, diff.getNewPath(), FileChangeType.ADDED);
                    case MODIFY -> new ChangedFile(diff.getOldPath(), diff.getNewPath(), FileChangeType.MODIFIED);
                    case DELETE -> new ChangedFile(diff.getOldPath(), null, FileChangeType.DELETED);
                    case RENAME -> new ChangedFile(diff.getOldPath(), diff.getNewPath(), FileChangeType.RENAMED);
                    default -> throw new IllegalStateException("Unexpected value: " + diff.getChangeType());
                };
                result.add(changedFile);
            }
            // 这里可以使用 JGit 的 DiffFormatter 来实现
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("计算差异文件失败", e);
        }
    }
}
