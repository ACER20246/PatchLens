package com.github.acer20246.patchlenscore.response;

import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 全局响应包装
 */
@RestControllerAdvice(basePackages = "com.github.acer20246.patchlenscore")
public class GlobalResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        Class<?> returnClass = returnType.getParameterType();
        if (Result.class.isAssignableFrom(returnClass)) {
            return false;
        }
        if (ResponseEntity.class.isAssignableFrom(returnClass)) {
            return false;
        }
        if (ProblemDetail.class.isAssignableFrom(returnClass)) {
            return false;
        }
        if (Resource.class.isAssignableFrom(returnClass)) {
            return false;
        }
        if (byte[].class.isAssignableFrom(returnClass)) {
            return false;
        }
        // String 使用 StringHttpMessageConverter,不能直接包装成 Result
        if (String.class.isAssignableFrom(returnClass)) {
            return false;
        }
        return true;
    }

    @Override
    public @Nullable Object beforeBodyWrite(@Nullable Object body,
                                            MethodParameter returnType,
                                            MediaType selectedContentType,
                                            Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                            ServerHttpRequest request,
                                            ServerHttpResponse response) {
        if (body instanceof Result<?>) {
            return body;
        }
        return Result.success(body);
    }
}
