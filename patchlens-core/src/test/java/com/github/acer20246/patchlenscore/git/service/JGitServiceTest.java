package com.github.acer20246.patchlenscore.git.service;

import com.github.acer20246.patchlenscore.git.model.ChangedFile;
import entity.Repository;
import enums.Platform;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.github.acer20246.patchlenscore.git.model.FileChangeType.*;
import static org.assertj.core.api.Assertions.assertThat;

class JGitServiceTest {
    @TempDir Path dir;
    private final JGitService service = new JGitService();
    private final Repository repo = Repository.builder()
            .id(1L).platform(Platform.GITHUB).owner("test").name("demo").build();
    private Git origin;
    private Path root;
    private String initialSha;

    @BeforeEach
    void setupRepository() throws Exception {
        ReflectionTestUtils.setField(service, "LOCAL_REPO_BASE_PATH", dir.toString());
        root = dir.resolve("origin");
        origin = Git.init().setInitialBranch("main").setDirectory(root.toFile()).call();
        Files.writeString(root.resolve("README.md"), "Intro");
        Files.writeString(root.resolve("old.md"), "Keep this content");
        Files.writeString(root.resolve("obsolete.md"), "Remove me");
        initialSha = commit("Initial files");

        // 预先克隆到服务使用的目录，让 fetch 只访问本地 origin。
        Git.cloneRepository().setURI(root.toUri().toString())
                .setDirectory(dir.resolve("1").toFile()).call().close();
    }

    @AfterEach
    void closeOrigin() {
        if (origin != null) {
            origin.close();
        }
    }

    @Test
    void skipsDiffWhenHeadIsAlreadyIndexed() {
        repo.setLastIndexedSha(initialSha);

        var result = service.syncAndDiff(repo, false);

        assertThat(result.fullSync()).isFalse();
        assertThat(result.headSha()).isEqualTo(initialSha);
        assertThat(result.changedFiles()).isEmpty();
    }

    @Test
    void detectsChangesSinceLastIndexedCommit() throws Exception {
        repo.setLastIndexedSha(initialSha);
        Files.writeString(root.resolve("README.md"), "Updated intro");
        Files.writeString(root.resolve("new.md"), "Fresh documentation");
        Files.move(root.resolve("old.md"), root.resolve("renamed.md"));
        Files.delete(root.resolve("obsolete.md"));
        String head = commit("Update docs");

        var result = service.syncAndDiff(repo, false);

        assertThat(result.fullSync()).isFalse();
        assertThat(result.baseSha()).isEqualTo(initialSha);
        assertThat(result.headSha()).isEqualTo(head);
        assertThat(result.changedFiles()).containsExactlyInAnyOrder(
                new ChangedFile(null, "new.md", ADDED),
                new ChangedFile("README.md", "README.md", MODIFIED),
                new ChangedFile("obsolete.md", null, DELETED),
                new ChangedFile("old.md", "renamed.md", RENAMED));
    }

    @Test
    void firstIndexScansAllFiles() {
        assertFullScan(false);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rescansAllFilesWhenForcedOrBaseCommitIsMissing(boolean force) {
        repo.setLastIndexedSha(force ? initialSha : "a".repeat(40));
        assertFullScan(force);
    }

    private void assertFullScan(boolean force) {
        var result = service.syncAndDiff(repo, force);

        assertThat(result.fullSync()).isTrue();
        assertThat(result.baseSha()).isNull();
        assertThat(result.headSha()).isEqualTo(initialSha);
        assertThat(result.changedFiles()).containsExactlyInAnyOrder(
                new ChangedFile(null, "README.md", ADDED),
                new ChangedFile(null, "old.md", ADDED),
                new ChangedFile(null, "obsolete.md", ADDED));
    }

    private String commit(String message) throws Exception {
        origin.add().addFilepattern(".").call();
        return origin.commit().setAll(true).setMessage(message)
                .setAuthor("Test", "test@example.org")
                .setCommitter("Test", "test@example.org").call().getName();
    }
}
