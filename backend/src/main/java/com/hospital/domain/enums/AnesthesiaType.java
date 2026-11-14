package com.hospital.domain.enums;

/**
 * 麻醉方式。
 */
public enum AnesthesiaType {
    /** 全身麻醉 */
    GENERAL,
    /** 局部浸润麻醉 */
    LOCAL,
    /** 硬膜外麻醉 */
    EPIDURAL,
    /** 蛛网膜下腔麻醉（腰麻） */
    SPINAL,
    /** 神经阻滞 */
    NERVE_BLOCK,
    /** 联合麻醉（如腰硬联合） */
    COMBINED,
    /** 监护下镇静镇痛（MAC） */
    SEDATION
}
