package com.hospital.common;

import lombok.Getter;

/**
 * 业务异常：用于表达可预期的业务规则冲突（如号源已满、重复挂号等）。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(String message) {
        this(400, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}
