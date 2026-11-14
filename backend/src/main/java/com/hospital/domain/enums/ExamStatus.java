package com.hospital.domain.enums;

/**
 * 检查/检验申请状态。
 */
public enum ExamStatus {
    /** 已开单（待执行） */
    ORDERED,
    /** 已采集标本（LIS） */
    COLLECTED,
    /** 已核收标本 */
    RECEIVED,
    /** 仪器检测中 */
    IN_PROGRESS,
    /** 已出报告 */
    REPORTED,
    /** 已取消 */
    CANCELLED
}
