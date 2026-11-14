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
 * AI 生成的康复计划：存储出院患者的个性化康复/随访建议。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "rehab_plan")
public class RehabPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "admission_id", nullable = false)
    private Long admissionId;

    @Column(name = "discharge_diagnosis", length = 500)
    private String dischargeDiagnosis;

    @Column(name = "mode", length = 32)
    private String mode; // rule_engine / llm_deepseek / fallback

    @Column(name = "medication_plan", columnDefinition = "TEXT")
    private String medicationPlan;

    @Column(name = "revisit_date", length = 64)
    private String revisitDate;

    @Column(name = "revisit_dept", length = 64)
    private String revisitDept;

    @Column(name = "diet_advice", columnDefinition = "TEXT")
    private String dietAdvice;

    @Column(name = "exercise_advice", columnDefinition = "TEXT")
    private String exerciseAdvice;

    @Column(name = "precautions", columnDefinition = "TEXT")
    private String precautions;

    @Column(nullable = false, length = 16)
    private String status = "ACTIVE"; // ACTIVE / ARCHIVED

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    @Transient
    private String patientName;
}
