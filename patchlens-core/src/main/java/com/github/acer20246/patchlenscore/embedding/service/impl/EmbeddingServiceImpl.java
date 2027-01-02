package com.github.acer20246.patchlenscore.embedding.service.impl;

import com.github.acer20246.patchlenscore.embedding.config.EmbeddingProperties;
import com.github.acer20246.patchlenscore.embedding.dto.EmbeddingDTO;
import com.github.acer20246.patchlenscore.embedding.service.EmbeddingService;
import com.github.acer20246.patchlenscore.embedding.vo.EmbeddingVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
public class EmbeddingServiceImpl implements EmbeddingService {

    private final EmbeddingProperties embeddingProperties;
    private final RestClient restClient;

    /**
     * 构造函数，初始化EmbeddingServiceImpl实例
     *
     * @param embeddingProperties the embedding properties
     */
    public EmbeddingServiceImpl(EmbeddingProperties embeddingProperties) {
        this.embeddingProperties = embeddingProperties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + embeddingProperties.getApiKey())
                .build();
    }

    /**
     * 将文本列表转换为嵌入向量列表
     *
     * @param texts the list of texts to embed
     * @return a list of float arrays representing the embeddings
     */
    @Override
    public List<float[]> embed(List<String> texts) {
        if(texts == null || texts.isEmpty()) {
            return List.of();
        }
        int batchSize = embeddingProperties.getBatchSize();
        List<float[]> embeddings = new java.util.ArrayList<>();
        for (int i = 0; i < texts.size(); i += batchSize) {
            int end = Math.min(i + batchSize, texts.size());
            List<String> batch = texts.subList(i, end);
            embeddings.addAll(embedBatch(batch));
        }
        return embeddings;
    }
    /**
     * 将一批文本转换为嵌入向量
     *
     * @param batch the batch of texts to embed
     * @return a list of float arrays representing the embeddings for the batch
     */
    private List<float[]> embedBatch(List<String> batch) {
        //构建请求
        EmbeddingDTO request = new EmbeddingDTO(
                embeddingProperties.getModel(),
                embeddingProperties.getDimensions(),
                batch
        );
        //调用API获取嵌入向量
        EmbeddingVO response = restClient.post()
                .uri(embeddingProperties.getUrl())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(EmbeddingVO.class);
        // 检查响应是否有效
        if(response == null || response.data() == null || response.data().size() != batch.size()) {
            throw new IllegalStateException("Embedding 返回数量异常");
        }
        // 将响应数据转换为嵌入向量列表
        float[][] vectors = new float[batch.size()][];
        for(var item : response.data()) {
            Integer index = item.index();
            float[] vector = item.embedding();

            // 检查索引和向量的有效性
            if(index == null || index < 0 || index >= batch.size() || vectors[index] != null) {
                throw new IllegalStateException("Embedding 返回索引异常");
            }

            // 检查向量的维度是否与配置的维度一致
            if(vector == null || vector.length != embeddingProperties.getDimensions()) {
                throw new IllegalStateException("Embedding 返回维度异常");
            }
            vectors[index] = vector;
        }
        log.info("向量生成完成，数量={}, 维度={}", batch.size(), embeddingProperties.getDimensions());
        return Arrays.asList(vectors);
    }

    /**
     * 获取RestClient实例
     *
     * @return the RestClient instance
     */
    public RestClient getRestClient() {
        return restClient;
    }

    /**
     * 获取EmbeddingProperties实例
     *
     * @return the EmbeddingProperties instance
     */
    public EmbeddingProperties getEmbeddingProperties() {
        return embeddingProperties;
    }
}
