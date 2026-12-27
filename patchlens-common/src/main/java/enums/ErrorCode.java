package enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 通用错误码枚举
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    BAD_REQUEST(400, "400", "请求参数错误"),
    UNAUTHORIZED(401, "401", "未认证或认证已失效"),
    FORBIDDEN(403, "403", "无权限执行该操作"),
    NOT_FOUND(404, "404", "资源不存在"),
    CONFLICT(409, "409", "资源冲突"),
    INTERNAL_ERROR(500, "500", "系统内部错误");

    private final int httpStatus;
    private final String code;
    private final String message;
}
