package com.hospital.domain.enums;

/**
 * 急诊就诊转归（结束去向）。
 */
public enum VisitOutcome {
    /** 回家 */
    HOME,
    /** 留观 */
    OBSERVATION,
    /** 转住院 */
    ADMISSION,
    /** 转院 */
    TRANSFER,
    /** 死亡 */
    DEATH
}
