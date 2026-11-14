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
 * 患者生命体征时间序列（ICU / 住院监护通用）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "patient_vital")
public class PatientVital {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "admission_id")
    private Long admissionId;

    /** 心率（次/分） */
    @Column(name = "hr")
    private Integer hr;

    /** 收缩压 mmHg */
    @Column(name = "sbp")
    private Integer sbp;

    /** 舒张压 mmHg */
    @Column(name = "dbp")
    private Integer dbp;

    /** 平均动脉压（自动计算或直接录入） */
    @Column(name = "map")
    private Integer map;

    /** 呼吸频率（次/分） */
    @Column(name = "rr")
    private Integer rr;

    /** 体温 ℃ */
    @Column(name = "temp")
    private Double temp;

    /** SpO2 % */
    @Column(name = "spo2")
    private Integer spo2;

    /** 意识水平：清醒/嗜睡/昏迷（AVPU） */
    @Column(name = "consciousness", length = 16)
    private String consciousness;

    /** GCS 评分 3-15 */
    @Column(name = "gcs")
    private Integer gcs;

    /** 尿量 ml（小时记录） */
    @Column(name = "urine_ml")
    private Integer urineMl;

    /** 备注 */
    @Column(name = "note", length = 500)
    private String note;

    /** 记录时间 */
    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    /** 录入护士 ID */
    @Column(name = "recorded_by")
    private Long recordedBy;

    @PrePersist
    void prePersist() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now();
        }
        // 自动计算 MAP = (SBP + 2*DBP) / 3
        if (map == null && sbp != null && dbp != null) {
            map = (sbp + 2 * dbp) / 3;
        }
    }
}
