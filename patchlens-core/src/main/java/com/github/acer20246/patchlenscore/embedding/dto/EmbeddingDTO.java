package com.github.acer20246.patchlenscore.embedding.dto;

import java.util.List;

public record EmbeddingDTO(
    String model,
    int dimensions,
    List<String> input
) {
}
