package com.github.acer20246.patchlenscore.repository.messaging;

import enums.SyncTrigger;

public record RepoSyncMessage(
        Long repoId,
        SyncTrigger trigger,   // 如 REGISTER / MANUAL / WEBHOOK
        long timestamp
) {}
