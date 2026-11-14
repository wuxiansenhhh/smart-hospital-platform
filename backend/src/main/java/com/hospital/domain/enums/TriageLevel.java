package com.hospital.domain.enums;

/**
 * 急诊预检分诊级别（按国家标准 5 级分诊）。
 */
public enum TriageLevel {
    /** I 级 濒危：生命体征不稳，需立即抢救（绿色通道） */
    I,
    /** II 级 危重：10 分钟内处理 */
    II,
    /** III 级 急症：30 分钟内处理 */
    III,
    /** IV 级 亚急症：1 小时内处理 */
    IV,
    /** V 级 非紧急：2 小时内处理 */
    V
}
