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
 * 随访任务：出院后第 3/7/14/30 天定时触发。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "followup_task")
public class FollowupTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "rehab_plan_id", nullable = false)
    private Long rehabPlanId;

    @Column(name = "task_type", length = 32)
    private String taskType; // SYMPTOM_CHECK / REVISIT_REMIND / LONGTERM_FOLLOWUP

    @Column(name = "days_after_discharge")
    private Integer daysAfterDischarge;

    @Column(name = "task_content", columnDefinition = "TEXT")
    private String taskContent;

    @Column(name = "scheduled_time")
    private LocalDateTime scheduledTime;

    @Column(name = "executed_at")
    private LocalDateTime executedAt;

    @Column(nullable = false, length = 16)
    private String status = "PENDING"; // PENDING / EXECUTED / FAILED

    @Column(name = "patient_response", columnDefinition = "TEXT")
    private String patientResponse;

    @Column(name = "is_abnormal")
    private Boolean isAbnormal = false;

    @Column(name = "abnormal_keywords", length = 255)
    private String abnormalKeywords;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
