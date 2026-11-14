package com.hospital.domain.enums;

/**
 * 药物相互作用严重程度。
 */
public enum InteractionSeverity {
    /** 禁忌 / 严重危险 */
    HIGH,
    /** 可能需要调整剂量或监控 */
    MEDIUM,
    /** 轻微，通常无需处理 */
    LOW
}
