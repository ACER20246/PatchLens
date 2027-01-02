package com.github.acer20246.patchlenscore.embedding.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
/**
 * Embedding配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "patchlens.embedding")
public class EmbeddingProperties {
    private String apiKey;
    private String url;
    private String model;
    private int dimensions;
    private int batchSize;
}
