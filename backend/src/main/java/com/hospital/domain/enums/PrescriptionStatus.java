package com.hospital.domain.enums;

/**
 * 电子处方状态（含互联网医院在线流转）。
 *
 * 流转：CREATED → SUBMITTED → PAID → REVIEWED → DISPENSING → DISPENSED
 * 任意节点可 CANCELLED。
 */
public enum PrescriptionStatus {
    /** 医生已开具，待提交 */
    CREATED,
    /** 已提交电子处方（互联网医院流转开始） */
    SUBMITTED,
    /** 患者已缴费 */
    PAID,
    /** 药师已审核通过（含 AI 合理用药校验） */
    REVIEWED,
    /** 药房正在发药 */
    DISPENSING,
    /** 已发药 */
    DISPENSED,
    /** 已作废 */
    CANCELLED
}
