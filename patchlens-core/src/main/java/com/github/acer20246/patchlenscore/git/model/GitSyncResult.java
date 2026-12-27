package com.github.acer20246.patchlenscore.git.model;

import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.util.List;
/**
 * 仓库同步结果
 * @param repoDir 仓库本地目录
 * @param baseSha 仓库同步的基础提交sha
 * @param headSha 仓库最新提交的sha
 * @param fullSync 是否为全量同步
 * @param changedFiles 变更文件列表
 */
public record GitSyncResult(
        @NotNull(message = "repoDir 不能为空")
        Path repoDir,
        String baseSha,
        String headSha,
        boolean fullSync,
        @NotNull(message = "changedFiles 不能为空")
        List<ChangedFile> changedFiles
) {
}
