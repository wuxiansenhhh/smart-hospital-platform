package com.hospital.domain;

import com.hospital.domain.enums.AsaStatus;
import com.hospital.domain.enums.SurgeryStatus;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 手术申请单：医生提交，含术前评估/麻醉访视（术前访视由麻醉医师填写）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "surgery_apply")
public class SurgeryApply {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "apply_no", unique = true, nullable = false, length = 32)
    private String applyNo;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(name = "dept_name", nullable = false, length = 32)
    private String deptName;

    /** 申请医生 */
    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "doctor_name", nullable = false, length = 32)
    private String doctorName;

    /** 术前诊断 */
    @Column(name = "pre_op_diagnosis", nullable = false, length = 200)
    private String preOpDiagnosis;

    /** 拟施手术名称 */
    @Column(name = "proposed_procedure", nullable = false, length = 200)
    private String proposedProcedure;

    /** 手术部位 */
    @Column(name = "surgery_site", length = 100)
    private String surgerySite;

    /** 体位 */
    @Column(name = "patient_position", length = 32)
    private String patientPosition;

    /** 急缓：0 择期 / 1 限期 / 2 急诊 */
    @Column(nullable = false)
    private Integer urgency = 0;

    /** 预计手术日期 */
    @Column(name = "expected_date")
    private LocalDate expectedDate;

    /** 拟施麻醉方式（术前预约，字符串） */
    @Column(name = "proposed_anesthesia", length = 32)
    private String proposedAnesthesia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SurgeryStatus status = SurgeryStatus.APPLIED;

    /** 申请备注 */
    @Column(length = 500)
    private String note;

    @Column(name = "apply_time", nullable = false, updatable = false)
    private LocalDateTime applyTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // ---- 术前评估/麻醉访视（由麻醉医师填写） ----

    @Column(name = "anesthesiologist_id")
    private Long anesthesiologistId;

    @Column(name = "anesthesiologist_name", length = 32)
    private String anesthesiologistName;

    @Enumerated(EnumType.STRING)
    @Column(length = 4)
    private AsaStatus asaStatus;

    @Column(name = "assessment_time")
    private LocalDateTime assessmentTime;

    /** 既往史/合并症 */
    @Column(name = "past_history", length = 1000)
    private String pastHistory;

    /** 过敏史 */
    @Column(name = "allergy", length = 500)
    private String allergy;

    /** 气道评估（Mallampati I-IV） */
    @Column(name = "airway", length = 32)
    private String airway;

    /** 检验/检查结果摘要 */
    @Column(name = "lab_summary", length = 1000)
    private String labSummary;

    /** 麻醉方案 */
    @Column(name = "anesthesia_plan", length = 1000)
    private String anesthesiaPlan;

    @PrePersist
    void prePersist() {
        if (applyTime == null) {
            applyTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private Integer age;

    @Transient
    private Integer gender;

    @Transient
    private Long surgeryId;
}
