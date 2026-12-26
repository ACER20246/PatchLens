package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * PR 审查任务状态（对应 pr_review_task.status）
 */
@Getter
@RequiredArgsConstructor
public enum ReviewTaskStatus {

    QUEUED("排队中"),
    RUNNING("审查中"),
    WAITING_APPROVAL("待人工审批"),
    PUBLISHED("已发布"),
    REJECTED("已拒绝"),
    OBSOLETE("已过时"),
    FAILED("执行失败");

    private final String description;
}
