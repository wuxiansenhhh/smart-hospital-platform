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
import java.time.LocalDateTime;

/**
 * ICU 评分记录：APACHE II / SOFA / qSOFA。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "apache_score")
public class ApacheScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "admission_id")
    private Long admissionId;

    /** APACHE II 总分（0-71） */
    @Column(name = "apache_ii")
    private Integer apacheIi;

    /** SOFA 总分（0-24） */
    @Column(name = "sofa")
    private Integer sofa;

    /** qSOFA（0-3） */
    @Column(name = "qsofa")
    private Integer qsofa;

    /** 意识状态评分 GCS */
    @Column(name = "gcs")
    private Integer gcs;

    /** 年龄加分（<44=0, 45-54=2, 55-64=3, 65+=5） */
    @Column(name = "age_points")
    private Integer agePoints;

    /** 急性生理评分 APACHE II 的 APS 部分（0-60） */
    @Column(name = "aps")
    private Integer aps;

    /** 慢性健康评分（CHS） */
    @Column(name = "chronic_health")
    private Integer chronicHealth;

    /**
     * 脓毒症风险等级：LOW / MEDIUM / HIGH
     * qSOFA >= 2 或 SOFA >= 2 表示疑似脓毒症。
     */
    @Column(name = "sepsis_risk", length = 16)
    private String sepsisRisk;

    @Column(name = "scored_at")
    private LocalDateTime scoredAt;

    @PrePersist
    void prePersist() {
        if (scoredAt == null) {
            scoredAt = LocalDateTime.now();
        }
    }
}
