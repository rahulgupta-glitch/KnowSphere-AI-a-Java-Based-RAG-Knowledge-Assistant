package com.knowsphere.common;

/** A model/embedding provider call failed. Message is internal; callers translate it to a safe API error. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message, Throwable cause) { super(message, cause); }
    public ExternalServiceException(String message) { super(message); }
}
