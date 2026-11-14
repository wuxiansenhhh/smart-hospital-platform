package com.hospital.domain.enums;

/**
 * 检查/检验类型。
 */
public enum ExamType {
    /** 检验（LIS）：血常规/生化等 */
    LIS,
    /** 影像检查（PACS/RIS）：CT/MRI/DR/超声 */
    PACS,
    /** 心电图（AI 判读） */
    ECG
}
