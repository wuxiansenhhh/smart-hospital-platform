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
 * 互联网医院线上问诊会话。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "consult_session")
public class ConsultSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_no", unique = true, nullable = false, length = 32)
    private String sessionNo;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    /** PENDING / IN_PROGRESS / COMPLETED / CANCELLED */
    @Column(nullable = false, length = 16)
    private String status = "PENDING";

    /** 主诉/症状描述 */
    @Column(name = "symptoms", length = 500)
    private String symptoms;

    /** 患者提交的诊断请求 */
    @Column(name = "chief_complaint", length = 300)
    private String chiefComplaint;

    /** 医生初步诊断 */
    @Column(length = 300)
    private String diagnosis;

    /** 治疗建议 */
    @Column(name = "treatment_plan", length = 500)
    private String treatmentPlan;

    /** 关联处方 ID（可选） */
    @Column(name = "prescription_id")
    private Long prescriptionId;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (startedAt == null) startedAt = LocalDateTime.now();
    }

    @Transient
    private String patientName;
    @Transient
    private String doctorName;
    @Transient
    private String department;
}
