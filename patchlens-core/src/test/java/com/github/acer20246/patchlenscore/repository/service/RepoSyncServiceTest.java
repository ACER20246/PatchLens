package com.github.acer20246.patchlenscore.repository.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.github.acer20246.patchlenscore.git.model.GitSyncResult;
import com.github.acer20246.patchlenscore.git.service.JGitService;
import com.github.acer20246.patchlenscore.index.service.RepoIndexService;
import com.github.acer20246.patchlenscore.repository.mapper.RepositoryMapper;
import com.github.acer20246.patchlenscore.repository.messaging.SyncTrigger;
import entity.Repository;
import enums.SyncStatus;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RepoSyncServiceTest {
    @Mock JGitService git;
    @Mock RepoIndexService index;
    @Mock RepositoryMapper repositories;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> locks;
    @InjectMocks RepoSyncService service;
    @Captor ArgumentCaptor<LambdaUpdateWrapper<Repository>> updates;

    @BeforeAll
    static void initRepositoryMetadata() {
        // 单元测试不启动 Spring，手动提供 LambdaUpdateWrapper 所需的列映射。
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Repository.class);
    }

    @BeforeEach
    void setupRedis() {
        when(redis.opsForValue()).thenReturn(locks);
    }

    @Test
    void skipsSyncWhenAnotherWorkerHoldsLock() {
        when(locks.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        service.syncRepository(1L, SyncTrigger.MANUAL, false);

        verifyNoInteractions(repositories, git, index);
        verifyNoMoreInteractions(redis);
    }

    @Test
    void recordsHeadOnlyAfterForcedIndexSucceeds() {
        GitSyncResult result = prepareSync(true);

        service.syncRepository(1L, SyncTrigger.MANUAL, true);

        var order = inOrder(repositories, index);
        order.verify(repositories).update(isNull(), updates.capture());
        order.verify(index).index(1L, result);
        order.verify(repositories).update(isNull(), updates.capture());
        assertThat(updates.getAllValues().getFirst().getParamNameValuePairs())
                .containsValue(SyncStatus.SYNCING).doesNotContainValue(result.headSha());
        assertThat(updates.getValue().getParamNameValuePairs())
                .containsValue(SyncStatus.READY).containsValue(result.headSha());
    }

    @Test
    void indexFailurePreservesCheckpointAndReleasesOwnLock() {
        GitSyncResult result = prepareSync(false);
        var failure = new IllegalStateException("索引失败");
        doThrow(failure).when(index).index(1L, result);

        assertThatThrownBy(() -> service.syncRepository(1L, SyncTrigger.MANUAL, false))
                .isSameAs(failure);

        verify(repositories, times(2)).update(isNull(), updates.capture());
        assertThat(updates.getValue().getParamNameValuePairs())
                .containsValue(SyncStatus.FAILED).doesNotContainValue(result.headSha());
        var token = ArgumentCaptor.forClass(String.class);
        verify(locks).setIfAbsent(eq("lock:repo:sync:1"), token.capture(), any(Duration.class));
        verify(redis).execute(any(RedisScript.class), eq(List.of("lock:repo:sync:1")), eq(token.getValue()));
    }

    private GitSyncResult prepareSync(boolean force) {
        var repo = Repository.builder().id(1L).lastIndexedSha("old").build();
        var result = new GitSyncResult(Path.of("."), "old", "new", force, List.of());
        when(locks.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(repositories.selectById(1L)).thenReturn(repo);
        when(git.syncAndDiff(repo, force)).thenReturn(result);
        return result;
    }
}
