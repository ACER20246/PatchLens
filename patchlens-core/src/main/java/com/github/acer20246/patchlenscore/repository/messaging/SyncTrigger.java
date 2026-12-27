package com.github.acer20246.patchlenscore.repository.messaging;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SyncTrigger {

    REGISTER("注册仓库"),
    MANUAL("手动触发"),
    WEBHOOK("Webhook 触发");

    private final String description;
}
