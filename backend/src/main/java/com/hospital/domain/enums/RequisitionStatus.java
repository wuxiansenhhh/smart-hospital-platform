package com.hospital.domain.enums;

/**
 * 药房请领单状态。
 */
public enum RequisitionStatus {
    /** 已申请（待审核） */
    REQUESTED,
    /** 已审核（待出库） */
    APPROVED,
    /** 已出库（完成） */
    ISSUED,
    /** 已驳回 */
    REJECTED
}
