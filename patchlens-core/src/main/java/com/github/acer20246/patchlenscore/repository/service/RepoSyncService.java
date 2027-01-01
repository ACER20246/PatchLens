package com.github.acer20246.patchlenscore.repository.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.acer20246.patchlenscore.git.model.GitSyncResult;
import com.github.acer20246.patchlenscore.git.service.JGitService;
import com.github.acer20246.patchlenscore.index.service.RepoIndexService;
import com.github.acer20246.patchlenscore.repository.mapper.RepositoryMapper;
import com.github.acer20246.patchlenscore.repository.messaging.SyncTrigger;
import entity.Repository;
import enums.SyncStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * 仓库同步服务类，负责处理仓库同步逻辑，包括获取锁、调用 JGitService 进行同步、更新仓库状态等。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepoSyncService {

    private static final String LOCK_KEY_PREFIX = "lock:repo:sync:";
    private static final Duration LOCK_TTL = Duration.ofMinutes(10);

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "   return redis.call('del', KEYS[1]) " +
                    "else " +
                    "   return 0 " +
                    "end",
            Long.class
    );

    private final JGitService jGitService;
    private final RepoIndexService repoIndexService;
    private final RepositoryMapper repositoryMapper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 同步仓库方法，尝试获取分布式锁，如果获取成功则调用 JGitService 进行同步，并根据同步结果更新仓库状态。
     *
     * @param repoId  仓库 ID
     * @param trigger 同步触发方式
     * @param force 是否强制重建索引
     */
    public void syncRepository(Long repoId, SyncTrigger trigger, boolean force) {
        // 在这里实现仓库同步逻辑，例如调用 JGitService 来拉取最新的代码
        log.info("开始同步仓库: {}, 触发方式: {}", repoId, trigger);
        String lockKey = LOCK_KEY_PREFIX + repoId;
        String lockValue = UUID.randomUUID().toString();
        // 非阻塞获取锁
        Boolean locked=redisTemplate.opsForValue().setIfAbsent(lockKey, lockValue, LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            log.info("仓库同步已被其他线程锁定, repoId={}, trigger={}", repoId, trigger);
            return;
        }
        try{
            // 拿到锁后在查库
            Repository repository = repositoryMapper.selectById(repoId);
            if (repository == null) {
                log.warn("未找到仓库: {}", repoId);
                return;
            }
            // 更新仓库的同步状态为正在同步
            updateStatus(repoId, SyncStatus.SYNCING,null);

            // 调用 JGitService 来拉取最新的代码，如果为 force，则忽略上次索引的提交，直接全量扫描
            GitSyncResult result = jGitService.syncAndDiff(repository, force);

            log.info("仓库 {} Git 同步完成: fullSync={}, headSha={}, 变更文件数={}",
                    repoId, result.fullSync(), result.headSha(), result.changedFiles().size());
            
            repoIndexService.index(repoId, result);
            updateStatus(repoId, SyncStatus.READY,result.headSha());
        } catch (Exception e) {
            log.error("仓库同步失败, repoId={}, trigger={}", repoId, trigger, e);
            // 更新仓库的同步状态为失败
            updateStatus(repoId, SyncStatus.FAILED,null);
            throw  e;
        } finally {
            // 释放锁
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), lockValue);
        }
    }

    /**
     * 更新仓库状态
     *
     * @param repoId   仓库 ID
     * @param status   仓库状态
     * @param headSha  仓库 HEAD SHA
     */
    private void updateStatus(Long repoId, SyncStatus status,String headSha) {
        LambdaUpdateWrapper<Repository> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(Repository::getId, repoId)
                .set(Repository::getSyncStatus, status);
        if(headSha!=null){
            wrapper.set(Repository::getLastIndexedSha, headSha);
        }
        repositoryMapper.update(null, wrapper);
    }


}
