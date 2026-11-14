package com.hospital.domain.enums;

/**
 * 手术切口清洁分级（用于感染监测）。
 */
public enum WoundClass {
    /** I 类：清洁切口 */
    CLEAN,
    /** II 类：清洁-污染切口 */
    CLEAN_CONTAMINATED,
    /** III 类：污染切口 */
    CONTAMINATED,
    /** IV 类：污秽-感染切口 */
    DIRTY
}
