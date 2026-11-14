package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 患者。身份证号唯一约束，存储时按需脱敏（见 PatientService）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "patient", uniqueConstraints = @UniqueConstraint(columnNames = "id_card"))
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String name;

    /** 性别：1 男，2 女 */
    @Column
    private Integer gender;

    @Column(name = "id_card", unique = true, nullable = false, length = 18)
    private String idCard;

    @Column(length = 20)
    private String phone;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(length = 255)
    private String address;

    /** 过敏史（逗号分隔）：如 青霉素,头孢类 */
    @Column(name = "allergy_history", length = 500)
    private String allergyHistory;

    /** 既往史 */
    @Column(name = "past_history", length = 500)
    private String pastHistory;

    /** 心电图信号文件绝对路径（.npy），供 AI 双分支神经网络判读使用 */
    @Column(name = "ecg_file_path", length = 500)
    private String ecgFilePath;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
