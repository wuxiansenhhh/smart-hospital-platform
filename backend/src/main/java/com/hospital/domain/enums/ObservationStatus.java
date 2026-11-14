package com.hospital.domain.enums;

/**
 * 急诊留观状态。
 */
public enum ObservationStatus {
    /** 在观 */
    OBSERVING,
    /** 离观（回家） */
    DISCHARGED,
    /** 转住院 */
    ADMITTED
}
