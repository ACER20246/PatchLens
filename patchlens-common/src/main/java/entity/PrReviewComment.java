package entity;

import enums.ApprovalStatus;
import enums.CommentSeverity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * PR 行级审查草稿表（对应表 pr_review_comment）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrReviewComment implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    private Long id;

    /** 所属审查任务 ID */
    private Long taskId;

    /** 目标文件相对路径 */
    private String filePath;

    /** 对应 PR Diff 中的新文件行号 */
    private Integer lineNum;

    /** 严重等级：P0_CRITICAL / P1_MAJOR / P2_MINOR */
    private CommentSeverity severity;

    /** Markdown 评论正文（可内含 suggestion 代码块） */
    private String body;

    /** 审批状态：PENDING / APPROVED / REJECTED / PUBLISHED */
    private ApprovalStatus approvalStatus;

    /** 回写 GitHub / Gitee 成功后的外部评论 ID */
    private String externalCommentId;

    /** 创建时间 */
    private OffsetDateTime createdAt;

    /** 更新时间（由数据库触发器自动刷新） */
    private OffsetDateTime updatedAt;
}
