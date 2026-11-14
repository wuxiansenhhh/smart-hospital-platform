package com.hospital.domain.enums;

/**
 * 急诊就诊状态。
 */
public enum EmergencyVisitStatus {
    /** 待接诊 */
    WAITING,
    /** 诊疗中 */
    IN_TREATMENT,
    /** 抢救中 */
    RESCUING,
    /** 留观中 */
    OBSERVING,
    /** 已结束 */
    COMPLETED
}
