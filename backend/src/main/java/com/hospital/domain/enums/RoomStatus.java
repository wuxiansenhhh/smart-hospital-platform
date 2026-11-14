package com.hospital.domain.enums;

/**
 * 手术室状态。
 */
public enum RoomStatus {
    /** 空闲 */
    IDLE,
    /** 使用中 */
    IN_USE,
    /** 术后消毒 */
    CLEANING,
    /** 维护 */
    MAINTENANCE
}
