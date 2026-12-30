package com.github.acer20246.patchlenscore.config;

import kafka.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
/**
 * Kafka 主题配置类
 */
@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic repoSyncTopic() {
        return TopicBuilder.name(KafkaTopics.REPO_SYNC)
                .partitions(3)
                .replicas(1)
                .build();
    }
    @Bean
    public NewTopic repoSyncDltTopic() {
        return TopicBuilder.name(KafkaTopics.REPO_SYNC_DLT)
                .partitions(3)
                .replicas(1)
                .build();
    }
}