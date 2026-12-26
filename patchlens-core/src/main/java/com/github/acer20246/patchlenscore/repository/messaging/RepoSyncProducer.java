package com.github.acer20246.patchlenscore.repository.messaging;

import kafka.KafkaTopics;
import enums.SyncTrigger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 用于发送仓库同步消息到 Kafka 的生产者组件
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RepoSyncProducer {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public void sendRepoSyncMessage(Long repositoryId, SyncTrigger trigger) {
        RepoSyncMessage msg = new RepoSyncMessage(repositoryId, trigger, System.currentTimeMillis());
        String payload = objectMapper.writeValueAsString(msg);
        String key = String.valueOf(repositoryId);
        kafkaTemplate.send(KafkaTopics.REPO_SYNC, key, payload)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("发送 repo.sync 消息失败, repoId={}", repositoryId, exception);
                    } else {
                        log.info("发送 repo.sync 成功, repoId={}, partition={}, offset={}",
                                repositoryId,
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
