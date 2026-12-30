package com.github.acer20246.patchlenscore.repository.messaging;

import com.github.acer20246.patchlenscore.repository.service.RepoSyncService;
import kafka.KafkaTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.Headers;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;


@Slf4j
@Component
@RequiredArgsConstructor
public class RepoSyncConsumer {

    private final ObjectMapper objectMapper;
    private final RepoSyncService repoSyncService;

    @KafkaListener(topics= KafkaTopics.REPO_SYNC,groupId ="${spring.kafka.consumer.group-id}")
    public void consumeRepoSyncMessage(String message) {
        RepoSyncMessage msg = objectMapper.readValue(message, RepoSyncMessage.class);
        log.info("接收到 repo.sync 消息: {}", msg);
            // 在这里处理消息，例如触发仓库同步逻辑
        repoSyncService.syncRepository(msg.repoId(), msg.trigger());
    }
    @KafkaListener(topics = KafkaTopics.REPO_SYNC_DLT, groupId = "${spring.kafka.consumer.group-id}-dlt")
    public void consumeDlt(ConsumerRecord<String, String> record) {
        try{
            Headers header = record.headers();
            // 从死信消息的 header 中获取原始消息的 topic、partition、offset 和异常信息
            String topic = header(header, KafkaHeaders.DLT_ORIGINAL_TOPIC);
            String partition = header(header, KafkaHeaders.DLT_ORIGINAL_PARTITION);
            String offset = header(header, KafkaHeaders.DLT_ORIGINAL_OFFSET);
            String exClass = header(header, KafkaHeaders.DLT_EXCEPTION_FQCN);
            String exMsg = header(header, KafkaHeaders.DLT_EXCEPTION_MESSAGE);
            log.error("repo.sync 死信: key={}, 原位置={}-{}-{}, 异常={}: {}, payload={}",
                    record.key(), topic, partition, offset, exClass, exMsg, record.value());

        }catch(Exception e) {
            log.error("处理 repo.sync 死信消息时发生异常", e);
        }
    }
    private String header(Headers headers, String name) {
        Header h = headers.lastHeader(name);
        return (h == null || h.value() == null) ? null : new String(h.value(), StandardCharsets.UTF_8);
    }
}
