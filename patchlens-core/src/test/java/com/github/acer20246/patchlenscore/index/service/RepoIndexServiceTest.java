package com.github.acer20246.patchlenscore.index.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.github.acer20246.patchlenscore.ast.parser.MarkdownChunkParser;
import com.github.acer20246.patchlenscore.embedding.config.EmbeddingProperties;
import com.github.acer20246.patchlenscore.embedding.service.EmbeddingService;
import com.github.acer20246.patchlenscore.git.model.ChangedFile;
import com.github.acer20246.patchlenscore.git.model.FileChangeType;
import com.github.acer20246.patchlenscore.git.model.GitSyncResult;
import com.github.acer20246.patchlenscore.index.mapper.CodeChunkMapper;
import com.github.acer20246.patchlenscore.index.mapper.CodeSymbolRefMapper;
import entity.CodeChunk;
import entity.CodeSymbolRef;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RepoIndexServiceTest {
    private final CodeChunkMapper chunks = mock(CodeChunkMapper.class);
    private final CodeSymbolRefMapper refs = mock(CodeSymbolRefMapper.class);
    private final EmbeddingService embeddings = mock(EmbeddingService.class);
    private final EmbeddingProperties properties = new EmbeddingProperties();
    private final RepoIndexService service = new RepoIndexService(chunks, refs, List.of(new MarkdownChunkParser()),
            embeddings, properties, TransactionOperations.withoutTransaction());

    @Test
    void unchangedIncrementalSyncLeavesIndexIntact(@TempDir Path dir) {
        service.index(1L, new GitSyncResult(dir, "same", "same", false, List.of()));

        verifyNoInteractions(chunks, refs, embeddings);
    }

    @Test
    void fullSyncReplacesOldIndexWithCommittedContent(@TempDir Path dir) throws Exception {
        Path readme = dir.resolve("README.md");
        Files.writeString(readme, "# Guide\nCommitted text");
        String head = commitFiles(dir);
        Files.writeString(readme, "Uncommitted changes");
        var files = List.of(new ChangedFile(null, "README.md", FileChangeType.ADDED));
        properties.setModel("test-model");
        float[] vector = new float[1024];
        when(embeddings.embed(anyList())).thenReturn(List.of(vector));

        service.index(1L, new GitSyncResult(dir, null, head, true, files));

        ArgumentCaptor<List<CodeChunk>> rows = ArgumentCaptor.captor();
        var order = inOrder(refs, chunks);
        order.verify(refs).delete(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        order.verify(chunks).delete(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        order.verify(chunks).insertRows(rows.capture());
        assertThat(rows.getValue()).singleElement().satisfies(chunk -> {
            assertThat(chunk.getRepoId()).isEqualTo(1L);
            assertThat(chunk.getFilePath()).isEqualTo("README.md");
            assertThat(chunk.getContent()).contains("Committed text");
            assertThat(chunk.getEmbedding()).isSameAs(vector);
            assertThat(chunk.getEmbeddingModel()).isEqualTo("test-model");
        });
    }

    @Test
    void renameClearsBothPathsBeforeIndexingNewFile(@TempDir Path dir) throws Exception {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, CodeChunk.class);
        TableInfoHelper.initTableInfo(assistant, CodeSymbolRef.class);
        Files.writeString(dir.resolve("new.md"), "Moved guide");
        var rename = new ChangedFile("old.md", "new.md", FileChangeType.RENAMED);
        when(embeddings.embed(anyList())).thenReturn(List.of(new float[1024]));

        service.index(1L, new GitSyncResult(dir, "base", commitFiles(dir), false, List.of(rename)));

        ArgumentCaptor<LambdaQueryWrapper<CodeChunk>> chunkDeletes = ArgumentCaptor.captor();
        ArgumentCaptor<LambdaQueryWrapper<CodeSymbolRef>> refDeletes = ArgumentCaptor.captor();
        ArgumentCaptor<List<CodeChunk>> rows = ArgumentCaptor.captor();
        var order = inOrder(refs, chunks);
        for (int i = 0; i < 2; i++) {
            order.verify(refs).delete(refDeletes.capture());
            order.verify(chunks).delete(chunkDeletes.capture());
        }
        order.verify(chunks).insertRows(rows.capture());
        assertDeletedPaths(chunkDeletes.getAllValues());
        assertDeletedPaths(refDeletes.getAllValues());
        assertThat(rows.getValue()).extracting(CodeChunk::getFilePath).containsExactly("new.md");
    }

    private static void assertDeletedPaths(List<? extends LambdaQueryWrapper<?>> deletes) {
        assertThat(deletes).extracting(query -> {
            // MyBatis-Plus 在生成条件 SQL 时才绑定参数。
            query.getSqlSegment();
            return Set.copyOf(query.getParamNameValuePairs().values());
        }).containsExactlyInAnyOrder(Set.of(1L, "old.md"), Set.of(1L, "new.md"));
    }

    @Test
    void skipsGeneratedAndUnsupportedFiles(@TempDir Path dir) throws Exception {
        Files.createDirectory(dir.resolve("build"));
        Files.writeString(dir.resolve("build/generated.md"), "Generated");
        Files.writeString(dir.resolve("notes.txt"), "Unsupported");
        var files = List.of(new ChangedFile(null, "build/generated.md", FileChangeType.ADDED),
                new ChangedFile(null, "notes.txt", FileChangeType.ADDED));

        service.index(1L, new GitSyncResult(dir, null, commitFiles(dir), true, files));

        verify(chunks, never()).insertRows(anyList());
        verify(refs, never()).insertRows(anyList());
        verifyNoInteractions(embeddings);
    }

    @Test
    void assignsVectorsInInputOrderAcrossFiles(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.md"), "First");
        Files.writeString(dir.resolve("b.md"), "Second");
        var files = List.of(new ChangedFile(null, "a.md", FileChangeType.ADDED),
                new ChangedFile(null, "b.md", FileChangeType.ADDED));
        float[] first = new float[1024];
        float[] second = new float[1024];
        when(embeddings.embed(List.of("First", "Second"))).thenReturn(List.of(first, second));

        service.index(1L, new GitSyncResult(dir, null, commitFiles(dir), true, files));

        ArgumentCaptor<List<CodeChunk>> rows = ArgumentCaptor.captor();
        verify(chunks).insertRows(rows.capture());
        assertThat(rows.getValue()).hasSize(2);
        assertThat(rows.getValue().get(0).getEmbedding()).isSameAs(first);
        assertThat(rows.getValue().get(1).getEmbedding()).isSameAs(second);
    }

    @Test
    void embeddingFailurePreservesOldIndex(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.md"), "First");
        var files = List.of(new ChangedFile(null, "a.md", FileChangeType.ADDED));
        var result = new GitSyncResult(dir, null, commitFiles(dir), true, files);
        when(embeddings.embed(anyList())).thenThrow(new IllegalStateException("timeout"));

        assertThatThrownBy(() -> service.index(1L, result)).hasMessage("timeout");
        verify(chunks).selectExistingEmbeddings(eq(1L), any(), anyList());
        verifyNoMoreInteractions(chunks);
        verifyNoInteractions(refs);
    }

    private String commitFiles(Path dir) throws Exception {
        try (Git git = Git.init().setDirectory(dir.toFile()).call()) {
            git.add().addFilepattern(".").call();
            return git.commit().setMessage("Add files").setAuthor("Test", "test@example.org")
                    .setCommitter("Test", "test@example.org").call().getName();
        }
    }
}
