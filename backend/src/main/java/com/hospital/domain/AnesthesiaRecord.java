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
 * 麻醉记录：诱导/维持用药、麻醉事件、生命体征摘要、并发症、术后评估。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "anesthesia_record")
public class AnesthesiaRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "surgery_id", nullable = false)
    private Long surgeryId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "anesthesiologist_id")
    private Long anesthesiologistId;

    @Column(name = "anesthesiologist_name", length = 32)
    private String anesthesiologistName;

    /** 麻醉开始时间 */
    @Column(name = "anesthesia_start")
    private LocalDateTime anesthesiaStart;

    /** 麻醉结束时间 */
    @Column(name = "anesthesia_end")
    private LocalDateTime anesthesiaEnd;

    /** 诱导用药 */
    @Column(name = "induction", length = 1000)
    private String induction;

    /** 维持用药 */
    @Column(name = "maintenance", length = 1000)
    private String maintenance;

    /** 麻醉用药明细（多行文本） */
    @Column(name = "medication", length = 2000)
    private String medication;

    /** 麻醉事件（如插管/拔管/低血压/心律失常） */
    @Column(name = "events", length = 2000)
    private String events;

    /** 生命体征摘要 */
    @Column(name = "vital_signs", length = 2000)
    private String vitalSigns;

    /** 输液量 ml */
    @Column(name = "infusion_volume")
    private Integer infusionVolume;

    /** 并发症 */
    @Column(name = "complication", length = 500)
    private String complication;

    /** 术后评估（如送回病房/PACU/ICU） */
    @Column(name = "post_op_assessment", length = 500)
    private String postOpAssessment;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String procedureName;
}
