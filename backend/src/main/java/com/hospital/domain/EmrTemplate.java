package com.hospital.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * 电子病历模板：结构化字段定义 + 内容模板（含 {{placeholder}}）。
 * scope: DEPT / DOCTOR / GLOBAL
 */
@Entity
@Table(name = "emr_templates")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmrTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    /** 分类：OUTPATIENT_INIT / INPATIENT_ADMISSION / FIRST_PROGRESS / DAILY_PROGRESS / DISCHARGE / OPERATION / OTHER */
    @Column(nullable = false, length = 32)
    private String category;

    /** 作用域：GLOBAL / DEPT / DOCTOR */
    @Column(nullable = false, length = 16)
    private String scope;

    @Column(name = "dept_id")
    private Long deptId;

    @Column(name = "doctor_id")
    private Long doctorId;

    /**
     * 结构化字段定义（JSON 文本）：
     * [ {"key":"chiefComplaint","label":"主诉","type":"textarea","required":true}, ... ]
     * type: text | textarea | select | number | date | datetime | diagnosis
     */
    @Column(columnDefinition = "TEXT")
    private String structure;

    /** 内容模板（纯文本，{{key}} 表示占位符） */
    @Column(name = "content_template", columnDefinition = "TEXT")
    private String contentTemplate;

    @Column(nullable = false)
    private Integer enabled = 1;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
