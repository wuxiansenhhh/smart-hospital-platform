package com.hospital.domain.enums;

/**
 * 急诊床位运营状态（显式存储）。
 *
 * <p>不包含 OCCUPIED：占用由「是否存在有效留观记录」推导，避免两个真相源。</p>
 */
public enum EmergencyBedOperationalStatus {
    /** 可用 */
    AVAILABLE,
    /** 清洁中 */
    CLEANING,
    /** 停用 */
    OUT_OF_SERVICE
}
