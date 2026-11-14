package com.hospital.domain.enums;

/**
 * ASA（美国麻醉医师协会）病情评估分级。
 */
public enum AsaStatus {
    /** I 级：正常健康 */
    I,
    /** II 级：轻度系统疾病 */
    II,
    /** III 级：严重系统疾病，功能受限 */
    III,
    /** IV 级：严重系统疾病，危及生命 */
    IV,
    /** V 级：濒危，不论手术与否难以存活 */
    V,
    /** VI 级：脑死亡，器官捐献 */
    VI
}
