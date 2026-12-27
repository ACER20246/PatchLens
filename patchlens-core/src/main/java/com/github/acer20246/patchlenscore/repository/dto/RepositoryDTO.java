package com.github.acer20246.patchlenscore.repository.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 输入仓库的url
 */
public record RepositoryDTO(
        @NotBlank(message = "repositoryUrl 不能为空")
        @Size(max = 500, message = "repositoryUrl 过长")
        String repositoryUrl
) {
}