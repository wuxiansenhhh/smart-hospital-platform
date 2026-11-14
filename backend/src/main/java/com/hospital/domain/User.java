package com.hospital.domain;

import com.hospital.domain.enums.Role;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 系统用户（医护/管理员）。密码以 SHA-256(salt+password) 存储；
 * 生产环境应替换为 BCrypt（引入 spring-security-crypto）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "sys_user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 50)
    private String username;

    /** 格式：salt:sha256hex */
    @Column(name = "password_hash", nullable = false, length = 128)
    private String passwordHash;

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** 医生角色关联的 doctorId（用于工作台身份） */
    @Column(name = "doctor_id")
    private Long doctorId;

    /** 患者角色关联的 patientId（用于患者移动端身份） */
    @Column(name = "patient_id")
    private Long patientId;

    @Column(nullable = false, length = 20)
    private Integer status = 1;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
