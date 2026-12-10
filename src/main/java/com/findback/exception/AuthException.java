package com.findback.exception;

/** 认证失败时提供可直接展示给用户的提示，必要时保留底层原因。 */
public final class AuthException extends RuntimeException {
    public AuthException(String message) {
        super(message);
    }

    public AuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
