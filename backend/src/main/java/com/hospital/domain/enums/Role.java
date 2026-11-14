package com.hospital.domain.enums;

/**
 * 系统角色（RBAC）。
 */
public enum Role {
    /** 系统管理员 */
    ADMIN,
    /** 医生 */
    DOCTOR,
    /** 护士 */
    NURSE,
    /** 挂号收费员 */
    REGISTRAR,
    /** 药师 */
    PHARMACIST,
    /** 医技技师（检验/影像/心电） */
    TECHNICIAN,
    /** 患者（患者移动端） */
    PATIENT
}
