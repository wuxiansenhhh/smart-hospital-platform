package com.hospital.domain.enums;

/**
 * 手术状态流转：申请 → 排程 → 术前准备 → 术中 → 复苏 → 完成（可取消）。
 */
public enum SurgeryStatus {
    /** 已申请（待排程） */
    APPLIED,
    /** 已排程（已分配手术室/麻醉医师） */
    SCHEDULED,
    /** 术前准备完成（麻醉访视完毕，可入室） */
    PRE_OP_READY,
    /** 手术进行中 */
    IN_PROGRESS,
    /** 术后复苏（PACU） */
    IN_PACU,
    /** 已完成 */
    COMPLETED,
    /** 已取消 */
    CANCELLED
}
