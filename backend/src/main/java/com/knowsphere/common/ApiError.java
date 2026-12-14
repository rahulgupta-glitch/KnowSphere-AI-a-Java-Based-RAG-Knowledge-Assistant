package com.knowsphere.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String code, String message, String requestId, Map<String, String> fieldErrors) {
    public static ApiError of(String code, String message, String requestId) {
        return new ApiError(code, message, requestId, null);
    }
}
