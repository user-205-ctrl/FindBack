package com.findback.exception;

/** 将 JDBC 或文件异常转为包含操作上下文的异常。 */
public final class DataAccessException extends RuntimeException {
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
