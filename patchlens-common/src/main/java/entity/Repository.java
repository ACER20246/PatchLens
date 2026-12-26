package entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import enums.Platform;
import enums.SyncStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;

/**
 * 接入的代码仓库表（对应表 repository）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Repository implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键 ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 代码托管平台：GITHUB / GITEE */
    private Platform platform;

    /** 仓库所属组织或用户名 */
    private String owner;

    /** 仓库名称 */
    private String name;

    /** 上次已完成索引的 Commit SHA */
    private String lastIndexedSha;

    /** 索引同步状态：INIT / SYNCING / READY / FAILED */
    private SyncStatus syncStatus;

    /** 创建时间 */
    private OffsetDateTime createdAt;

    /** 更新时间（由数据库触发器自动刷新） */
    private OffsetDateTime updatedAt;
}
