package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 仓库索引同步状态（对应 repository.sync_status）
 */
@Getter
@RequiredArgsConstructor
public enum SyncStatus {

    INIT("未初始化"),
    SYNCING("同步索引中"),
    READY("已就绪"),
    FAILED("同步失败");

    private final String description;
}
