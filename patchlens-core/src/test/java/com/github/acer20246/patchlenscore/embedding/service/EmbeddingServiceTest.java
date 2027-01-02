package com.github.acer20246.patchlenscore.embedding.service;


import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class EmbeddingServiceTest {

    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void testEmbedding() {

        List<String> texts = List.of(
                "public void login() { checkPassword(); }",
                "public void register() { saveUser(); }"
        );

        List<float[]> result =
                embeddingService.embed(texts);

        assertEquals(2, result.size());

        for (float[] vector : result) {

            assertEquals(1024, vector.length);

            System.out.println(
                    Arrays.toString(Arrays.copyOf(vector, 5))
            );
        }
    }
}