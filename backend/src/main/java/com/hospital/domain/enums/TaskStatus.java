package com.hospital.domain.enums;

/**
 * 医院统一任务状态（任务闭环：待派单 → 已派单 → 处理中 → 已完成 → 已关闭）。
 * 对应文档第九章：Event → Alert → Task → 处理人 → Processing → Completed → Closed。
 */
public enum TaskStatus {
    /** 待派单 */
    PENDING,
    /** 已派单 */
    ASSIGNED,
    /** 处理中 */
    PROCESSING,
    /** 已完成 */
    COMPLETED,
    /** 已关闭 */
    CLOSED
}
