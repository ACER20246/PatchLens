package entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 轻量跨文件符号引用表（对应表 code_symbol_ref）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeSymbolRef implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    private Long id;

    /** 所属仓库 ID */
    private Long repoId;

    /** 调用方所在文件相对路径 */
    private String filePath;

    /** 调用方符号（方法） */
    private String callerSymbol;

    /** 被调用符号（方法名或类名） */
    private String calleeName;

    /** 调用所在行号 */
    private Integer lineNum;
}
