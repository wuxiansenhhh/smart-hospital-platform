package com.hospital.common;

/**
 * 资源冲突异常：床位被占用、状态不允许、重复操作、并发抢占资源。
 *
 * <p>由 {@link GlobalExceptionHandler} 映射为 HTTP 409。
 * 参数错误仍使用 {@link BusinessException}（HTTP 400），
 * 两类异常不可混用。</p>
 */
public class BusinessConflictException extends BusinessException {

    public BusinessConflictException(String message) {
        super(409, message);
    }
}
