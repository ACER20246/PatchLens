package entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * Agent 工具调用轨迹表（对应表 agent_trace_step）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentTraceStep implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    private Long id;

    /** 所属审查任务 ID */
    private Long taskId;

    /** 步骤序号 */
    private Integer stepNo;

    /** 调用的工具名称 */
    private String toolName;

    /** 工具调用参数（JSON 字符串，对应 JSONB） */
    private String toolArgs;

    /** 工具返回结果摘要 */
    private String toolResultSummary;

    /** 创建时间 */
    private OffsetDateTime createdAt;
}
