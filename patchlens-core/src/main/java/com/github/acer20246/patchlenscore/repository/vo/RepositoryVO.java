package com.github.acer20246.patchlenscore.repository.vo;

import entity.Repository;
import enums.Platform;
import enums.SyncStatus;
import java.time.OffsetDateTime;

/**
 *RepositoryVO响应类
 */
public record RepositoryVO(
        Long id,
        Platform platform,
        String owner,
        String name,
        String lastIndexedSha,
        SyncStatus syncStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static RepositoryVO from(Repository repository) {
        return new RepositoryVO(
                repository.getId(),
                repository.getPlatform(),
                repository.getOwner(),
                repository.getName(),
                repository.getLastIndexedSha(),
                repository.getSyncStatus(),
                repository.getCreatedAt(),
                repository.getUpdatedAt()
        );
    }
}
