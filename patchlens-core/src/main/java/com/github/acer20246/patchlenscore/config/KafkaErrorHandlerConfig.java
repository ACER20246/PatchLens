package com.github.acer20246.patchlenscore.config;

import kafka.KafkaTopics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import tools.jackson.core.JacksonException;

import java.time.Duration;

/**
 * Kafka 错误处理配置类
 */
@Configuration
public class KafkaErrorHandlerConfig {
    @Bean
    public DefaultErrorHandler defaultErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        // 创建 DeadLetterPublishingRecoverer，将失败的消息发送到 DLT 主题
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(KafkaTopics.REPO_SYNC_DLT, record.partition()));

        recoverer.setFailIfSendResultIsError(true);
        // 设置等待发送结果的超时时间为 5 秒
        recoverer.setWaitForSendResultTimeout(Duration.ofSeconds(5));

        // 创建 DefaultErrorHandler，设置重试次数为 3 次，间隔为 1 秒
        ExponentialBackOffWithMaxRetries  backOff = new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1000L); // 初始间隔为 1秒
        backOff.setMultiplier(2.0); // 每次重试间隔翻倍
        backOff.setMaxInterval(10000L); // 最大间隔为 10秒

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        // 对 JacksonException 不进行重试，直接发送到 DLT
        handler.addNotRetryableExceptions(JacksonException.class, IllegalArgumentException.class);
        return handler;
    }
}
