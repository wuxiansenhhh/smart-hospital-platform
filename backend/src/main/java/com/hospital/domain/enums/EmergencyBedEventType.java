package com.hospital.domain.enums;

/**
 * 急诊床位资源状态事件类型。
 */
public enum EmergencyBedEventType {
    /** 分配（入观） */
    ASSIGNED,
    /** 释放（离观 / 转住院） */
    RELEASED,
    /** 清洁完成 */
    CLEANING_COMPLETED,
    /** 停用 */
    OUT_OF_SERVICE,
    /** 恢复使用 */
    RESTORED
}
