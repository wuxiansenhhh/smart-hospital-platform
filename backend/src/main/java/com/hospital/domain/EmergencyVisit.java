package com.hospital.domain;

import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.VisitOutcome;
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
import java.time.LocalDateTime;

/**
 * 急诊就诊记录：关联分诊记录，接诊医生、急诊病历、状态与转归。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_visit")
public class EmergencyVisit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "visit_no", unique = true, nullable = false, length = 32)
    private String visitNo;

    @Column(name = "triage_id", nullable = false)
    private Long triageId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id")
    private Long doctorId;

    @Column(name = "triage_level", nullable = false, length = 4)
    private String triageLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private EmergencyVisitStatus status = EmergencyVisitStatus.WAITING;

    /** 急诊病历主诉/现病史 */
    @Column(name = "chief_complaint", length = 500)
    private String chiefComplaint;

    /** 现病史 */
    @Column(name = "present_illness", length = 2000)
    private String presentIllness;

    /** 既往史 */
    @Column(name = "past_history", length = 1000)
    private String pastHistory;

    /** 体格检查 */
    @Column(name = "physical_exam", length = 2000)
    private String physicalExam;

    /** 急诊诊断 */
    @Column(length = 1000)
    private String diagnosis;

    /** 处理意见 */
    @Column(name = "treatment_plan", length = 2000)
    private String treatmentPlan;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private VisitOutcome outcome;

    @Column(name = "visit_time", nullable = false, updatable = false)
    private LocalDateTime visitTime;

    @Column(name = "doctor_time")
    private LocalDateTime doctorTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (visitTime == null) {
            visitTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String doctorName;

    @Transient
    private Integer age;

    @Transient
    private Integer gender;
}
