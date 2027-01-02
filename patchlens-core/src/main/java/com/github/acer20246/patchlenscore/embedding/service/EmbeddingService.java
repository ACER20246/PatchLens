package com.github.acer20246.patchlenscore.embedding.service;


import java.util.List;

public interface EmbeddingService {

    List<float[]> embed(List<String> texts);
}
