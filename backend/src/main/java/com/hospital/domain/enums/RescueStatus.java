package com.hospital.domain.enums;

/**
 * 抢救记录状态。
 */
public enum RescueStatus {
    /** 进行中 */
    ONGOING,
    /** 抢救成功 */
    COMPLETED,
    /** 终止（放弃） */
    TERMINATED
}
