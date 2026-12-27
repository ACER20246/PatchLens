package com.github.acer20246.patchlenscore.response;
/**
 * 统一的 API 响应结果封装类。
 *
 * @param <T> 响应数据的类型
 */
public record Result<T>(
        String code,
        String message,
        T data
) {
    public static <T> Result<T> success(T data) {
        return new Result<>("200", "Success", data);
    }
    public static <T> Result<T> error(String code, String message) {
        return new Result<>(code, message, null);
    }
    public static <T> Result<T> success() {
        return new Result<>("200", "Success", null);
    }
}
