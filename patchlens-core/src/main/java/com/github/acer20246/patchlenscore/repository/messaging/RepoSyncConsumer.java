package com.github.acer20246.patchlenscore.repository.messaging;

import com.github.acer20246.patchlenscore.repository.service.RepoSyncService;
import kafka.KafkaTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class RepoSyncConsumer {

    private final ObjectMapper objectMapper;
    private final RepoSyncService repoSyncService;

    @KafkaListener(topics= KafkaTopics.REPO_SYNC,groupId ="${spring.kafka.consumer.group-id}")
    public void consumeRepoSyncMessage(String message) {
        try {
            RepoSyncMessage msg = objectMapper.readValue(message, RepoSyncMessage.class);
            log.info("接收到 repo.sync 消息: {}", msg);
            // 在这里处理消息，例如触发仓库同步逻辑
            repoSyncService.syncRepository(msg.repoId(), msg.trigger());
        } catch (Exception e) {
            log.error("处理 repo.sync 消息失败: {}", message, e);
        }
    }
}
