package com.findback.exception;

/** 面向界面的物品业务错误。 */
public final class ItemException extends RuntimeException {
    public ItemException(String message) {
        super(message);
    }

    public ItemException(String message, Throwable cause) {
        super(message, cause);
    }
}
