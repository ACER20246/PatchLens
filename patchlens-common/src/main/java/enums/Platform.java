package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 代码托管平台（对应 repository.platform）
 */
@Getter
@RequiredArgsConstructor
public enum Platform {

    GITHUB("GitHub"),
    GITEE("Gitee");

    private final String description;
}
