package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 行级审查评论审批状态（对应 pr_review_comment.approval_status）
 */
@Getter
@RequiredArgsConstructor
public enum ApprovalStatus {

    PENDING("待审批"),
    APPROVED("已通过"),
    REJECTED("已拒绝"),
    PUBLISHED("已回写");

    private final String description;
}
