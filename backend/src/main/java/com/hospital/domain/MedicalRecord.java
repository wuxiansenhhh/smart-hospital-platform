package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 电子病历（EMR）门诊病历。保存时调用 AI 服务做病历质控并记录评分。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "medical_record")
public class MedicalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "record_no", unique = true, nullable = false, length = 32)
    private String recordNo;

    @Column(name = "visit_id", nullable = false)
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    /** 主诉 */
    @Column(name = "chief_complaint", nullable = false, length = 500)
    private String chiefComplaint;

    /** 现病史 */
    @Lob
    @Column(name = "present_illness", columnDefinition = "TEXT")
    private String presentIllness;

    /** 既往史 */
    @Lob
    @Column(name = "past_history", columnDefinition = "TEXT")
    private String pastHistory;

    /** 查体 */
    @Lob
    @Column(name = "physical_exam", columnDefinition = "TEXT")
    private String physicalExam;

    /** 诊断 */
    @Column(name = "diagnosis", nullable = false, length = 500)
    private String diagnosis;

    /** 处置计划 */
    @Lob
    @Column(name = "plan", columnDefinition = "TEXT")
    private String plan;

    /** AI 质控评分（0-100，AI 不可用时为 100） */
    @Column(name = "ai_qc_score")
    private Integer aiQcScore;

    /** AI 质控问题明细（JSON 数组字符串） */
    @Lob
    @Column(name = "ai_qc_issues", columnDefinition = "TEXT")
    private String aiQcIssues;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
