package com.github.acer20246.patchlenscore.repository.messaging;

public record RepoSyncMessage(
        Long repoId,
        SyncTrigger trigger,   // 如 REGISTER / MANUAL / WEBHOOK
        long timestamp,
        Boolean forceSync
) {}
