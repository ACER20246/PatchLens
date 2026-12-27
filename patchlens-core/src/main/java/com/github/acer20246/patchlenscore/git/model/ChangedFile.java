package com.github.acer20246.patchlenscore.git.model;

import jakarta.validation.constraints.NotNull;

/**
 * 文件变更记录
 * @param oldPath 旧文件路径
 * @param newPath 新文件路径
 * @param type 变更类型
 */
public record ChangedFile(
    String oldPath,
    String newPath,
    @NotNull(message = "type 不能为空")
    FileChangeType type
) {
}
