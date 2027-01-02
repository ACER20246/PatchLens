package com.github.acer20246.patchlenscore.embedding.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Embedding响应VO
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EmbeddingVO(
        List<EmbeddingData> data
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbeddingData(
            float[] embedding,
            int index
    ) {
    }
}
