package com.github.acer20246.patchlenscore.git.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 文件变更类型枚举
 */
@Getter
@RequiredArgsConstructor
public enum FileChangeType {
    ADDED("新增"),
    MODIFIED("修改"),
    DELETED("删除"),
    RENAMED("重命名");


    private final String description;
}
