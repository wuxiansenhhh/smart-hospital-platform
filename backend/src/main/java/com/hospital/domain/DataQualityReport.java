package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * 数据质量扫描报告：一次规则扫描的结果快照。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "data_quality_report")
public class DataQualityReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 规则数 */
    @Column(name = "rule_count")
    private Integer ruleCount;

    /** 检测的总行数 */
    @Column(name = "total_rows")
    private Integer totalRows;

    /** 问题行数 */
    @Column(name = "issue_rows")
    private Integer issueRows;

    /** 质量评分 0-100 */
    @Column
    private Integer score;

    /** 各维度问题统计 JSON */
    @Column(name = "dimension_stats", length = 2000)
    private String dimensionStats;

    /** 问题明细 JSON（前 100 条） */
    @Column(name = "issues_detail", length = 4000)
    private String issuesDetail;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
