package com.hospital.domain.enums;

/**
 * 预约/挂号状态。
 */
public enum AppointmentStatus {
    /** 已预约 */
    BOOKED,
    /** 已就诊 */
    VISITED,
    /** 已取消 */
    CANCELLED,
    /** 爽约 */
    NOSHOW
}
