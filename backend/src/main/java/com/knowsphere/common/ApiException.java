package com.knowsphere.common;

import org.springframework.http.HttpStatus;

/** An error that is safe to show to the caller. Never put internal details in the message. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }

    /** Used for both "missing" and "not yours" so the existence of other users' data is never revealed. */
    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found", "The requested resource was not found.");
    }
    public static ApiException badRequest(String code, String msg) { return new ApiException(HttpStatus.BAD_REQUEST, code, msg); }
    public static ApiException forbidden(String msg) { return new ApiException(HttpStatus.FORBIDDEN, "forbidden", msg); }
    public static ApiException conflict(String code, String msg) { return new ApiException(HttpStatus.CONFLICT, code, msg); }
    public static ApiException tooManyRequests() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", "Too many requests. Please wait a moment and try again.");
    }
    public static ApiException unavailable(String msg) { return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "unavailable", msg); }
    public static ApiException badGateway(String msg) { return new ApiException(HttpStatus.BAD_GATEWAY, "upstream_unavailable", msg); }
}
