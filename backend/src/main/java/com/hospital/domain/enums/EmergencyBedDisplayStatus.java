package com.hospital.domain.enums;

/**
 * 急诊床位展示状态：运营状态 + 由留观记录推导出的 OCCUPIED，不落库。
 */
public enum EmergencyBedDisplayStatus {
    /** 可用 */
    AVAILABLE,
    /** 占用（存在有效留观记录时推导得出） */
    OCCUPIED,
    /** 清洁中 */
    CLEANING,
    /** 停用 */
    OUT_OF_SERVICE
}
