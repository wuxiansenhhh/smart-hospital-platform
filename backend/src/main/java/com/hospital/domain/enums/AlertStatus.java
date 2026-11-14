package com.hospital.domain.enums;

/**
 * 医院统一告警状态（告警闭环：待处理 → 处理中 → 已处理 → 已关闭）。
 */
public enum AlertStatus {
    /** 待处理 */
    PENDING,
    /** 处理中 */
    PROCESSING,
    /** 已处理 */
    RESOLVED,
    /** 已关闭 */
    CLOSED
}
