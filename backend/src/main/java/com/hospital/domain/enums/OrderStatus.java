package com.hospital.domain.enums;

/**
 * 住院医嘱执行状态。
 */
public enum OrderStatus {
    /** 草稿（医生开立但未提交） */
    DRAFT,
    /** 执行中（待校对，默认开立后即进入此状态） */
    ACTIVE,
    /** 已校对（待执行） */
    CHECKED,
    /** 已执行 */
    EXECUTED,
    /** 已停止（长期医嘱被医生停止） */
    STOPPED,
    /** 已作废（医生主动作废，带原因） */
    CANCELLED
}
