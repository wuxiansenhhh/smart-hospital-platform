package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * 数据质量规则：可配置的检测规则。
 * 用于数据治理中心扫描业务表，发现缺失/重复/异常/不一致数据。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "data_quality_rule")
public class DataQualityRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 规则名称，如 "患者电话不能为空" */
    @Column(nullable = false, length = 100)
    private String name;

    /** 检测维度：COMPLETENESS / UNIQUENESS / CONSISTENCY / VALIDITY */
    @Column(nullable = false, length = 32)
    private String dimension;

    /** 目标表名，如 "patient" */
    @Column(name = "target_table", nullable = false, length = 64)
    private String targetTable;

    /** 目标字段名，如 "phone" */
    @Column(name = "target_column", length = 64)
    private String targetColumn;

    /**
     * 规则表达式（简化 DSL）：
     * 完整性: NOT_NULL
     * 唯一性: UNIQUE
     * 有效性: RANGE:0-150 或 REGEX:^1[3-9]\d{9}$
     * 一致性: MATCHES:other_table.column
     */
    @Column(nullable = false, length = 200)
    private String expression;

    /** 是否启用 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 严重级别：HIGH / MEDIUM / LOW */
    @Column(length = 16)
    private String severity = "MEDIUM";

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
