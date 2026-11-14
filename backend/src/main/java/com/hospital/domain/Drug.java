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
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 药品字典与库存（Phase 3 简化：药库/药房库存合一）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "drug")
public class Drug {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    /** 规格，如 0.25g*24片 */
    @Column(length = 60)
    private String spec;

    @Column(length = 20)
    private String unit;

    @Column(precision = 10, scale = 2, nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private Integer stock = 0;

    /** 分类：西药/中成药/中草药 */
    @Column(length = 20)
    private String category;

    /** 抗菌药物分级：0=非抗菌 1=非限制级 2=限制级 3=特殊使用级 */
    @Column(name = "antibiotic_level", nullable = false)
    private Integer antibioticLevel = 0;

    /** 是否处方药 */
    @Column(name = "prescription_required", nullable = false)
    private Boolean prescriptionRequired = true;

    @Column(name = "status", nullable = false)
    private Integer status = 1;

    /** 每日最大剂量（药品通用名层面），单位 mg/日；0 或 null 表示不限 */
    @Column(name = "daily_max_dose")
    private Integer dailyMaxDose;

    /** 过敏标签（逗号分隔）：如 青霉素,头孢 */
    @Column(name = "allergy_tags", length = 200)
    private String allergyTags;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
