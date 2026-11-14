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
import javax.persistence.Transient;
import java.time.LocalDateTime;

/**
 * 住院护理记录：生命体征 + 护理评估 + 措施。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "nursing_record")
public class NursingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admission_id", nullable = false)
    private Long admissionId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "record_time", nullable = false, updatable = false)
    private LocalDateTime recordTime;

    @Column(name = "nurse_id", nullable = false)
    private Long nurseId;

    /** 生命体征：体温/脉搏/呼吸/收缩压/舒张压/血氧/疼痛评分/意识 */
    private Double temperature;
    private Integer pulse;
    private Integer respiration;
    private Integer systolic;
    private Integer diastolic;
    private Integer spo2;
    private Integer painScore;
    @Column(length = 16)
    private String consciousness;

    @Column(name = "nursing_measures", length = 1000)
    private String nursingMeasures;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (recordTime == null) {
            recordTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String nurseName;
}
