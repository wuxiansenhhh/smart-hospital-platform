package com.hospital.domain.enums;

/**
 * 就诊状态。
 */
public enum VisitStatus {
    /** 就诊中（医生已接诊，病历书写中） */
    IN_PROGRESS,
    /** 就诊完成（病历保存/结束就诊） */
    COMPLETED
}
