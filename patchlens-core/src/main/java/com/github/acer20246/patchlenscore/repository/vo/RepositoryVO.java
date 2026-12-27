package com.github.acer20246.patchlenscore.repository.vo;

import enums.Platform;
import enums.SyncStatus;
import java.time.OffsetDateTime;

public record RepositoryVO(
        Long id,
        Platform platform,
        String owner,
        String name,
        SyncStatus syncStatus,
        OffsetDateTime createdAt
) {
}
