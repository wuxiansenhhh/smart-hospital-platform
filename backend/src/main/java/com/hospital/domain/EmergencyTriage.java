package com.hospital.domain;

import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.TriageLevel;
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
 * 急诊预检分诊记录：患者、主诉、生命体征、分诊级别、绿色通道。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_triage")
public class EmergencyTriage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "triage_no", unique = true, nullable = false, length = 32)
    private String triageNo;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "nurse_id", nullable = false)
    private Long nurseId;

    @Column(nullable = false, length = 255)
    private String chiefComplaint;

    /** 生命体征 */
    private Double temperature;
    private Integer pulse;
    private Integer respiration;
    private Integer systolic;
    private Integer diastolic;
    private Integer spo2;
    @Column(length = 16)
    private String consciousness;

    @Enumerated(EnumType.STRING)
    @Column(name = "triage_level", nullable = false, length = 4)
    private TriageLevel triageLevel = TriageLevel.IV;

    @Enumerated(EnumType.STRING)
    @Column(name = "green_channel", nullable = false, length = 16)
    private GreenChannel greenChannel = GreenChannel.NONE;

    /** 分诊评分（用于解释级别） */
    private Integer score = 0;

    /** 分诊说明（评分依据） */
    @Column(length = 500)
    private String rationale;

    @Column(name = "triage_time", nullable = false, updatable = false)
    private LocalDateTime triageTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (triageTime == null) {
            triageTime = LocalDateTime.now();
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

    @Transient
    private Long visitId;
}
