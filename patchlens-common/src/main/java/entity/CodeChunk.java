package entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * AST 代码切片与向量表（对应表 code_chunk）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeChunk implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    private Long id;

    /** 所属仓库 ID */
    private Long repoId;

    /** 文件相对路径 */
    private String filePath;

    /** 符号名称，如 com.foo.OrderService#createOrder */
    private String symbolName;

    /** 起始行号 */
    private Integer startLine;

    /** 结束行号 */
    private Integer endLine;

    /** 代码切片原文 */
    private String content;

    /** 代码切片内容的哈希值，用于快速去重 */
    private String contentHash;

    /** 代码切片使用的向量模型和版本 */
    private String embeddingModel;

    /** 代码向量（对应 vector(1024)） */
    private float[] embedding;
}
