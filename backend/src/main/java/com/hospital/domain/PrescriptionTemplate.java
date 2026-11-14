package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 处方模板（常用方 / AI 辅助开方）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "prescription_template")
public class PrescriptionTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** 适用疾病 / 诊断 */
    @Column(name = "applicable_disease", length = 200)
    private String applicableDisease;

    /** 创建者 ID（null = 系统内置） */
    @Column(name = "created_by")
    private Long createdBy;

    /** 分类：COMMON_PEDS / COMMON_RESP / COMMON_DIGEST / CHRONIC_HYPERTENSION / CHRONIC_DIABETES 等 */
    @Column(length = 32)
    private String category;

    /** 药品列表 JSON：[{"drugId":x,"drugName":"","dosage":"","frequency":"","duration":"","quantity":""}] */
    @Lob
    @Column(name = "items_json", columnDefinition = "TEXT")
    private String itemsJson;

    /** 使用次数（每次被应用 +1） */
    @Column(name = "usage_count")
    private Integer usageCount = 0;

    /** 备注 */
    @Column(length = 200)
    private String note;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
