package entity;

import enums.ReviewTaskStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * PR 审查任务与状态机核心表（对应表 pr_review_task）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrReviewTask implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    private Long id;

    /** 所属仓库 ID */
    private Long repoId;

    /** PR 编号 */
    private Integer prNumber;

    /** PR 基准 Commit SHA */
    private String baseCommitSha;

    /** PR 最新 Commit SHA */
    private String headCommitSha;

    /** 任务状态：QUEUED / RUNNING / WAITING_APPROVAL / PUBLISHED / REJECTED / OBSOLETE / FAILED */
    private ReviewTaskStatus status;

    /** 审查总结 */
    private String summary;

    /** 失败时的错误信息 */
    private String errorMessage;

    /** 创建时间 */
    private OffsetDateTime createdAt;

    /** 更新时间（由数据库触发器自动刷新） */
    private OffsetDateTime updatedAt;
}
