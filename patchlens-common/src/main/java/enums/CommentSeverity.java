package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 行级审查评论严重等级（对应 pr_review_comment.severity）
 */
@Getter
@RequiredArgsConstructor
public enum CommentSeverity {

    P0_CRITICAL("严重缺陷"),
    P1_MAJOR("重要问题"),
    P2_MINOR("轻微建议");

    private final String description;
}
