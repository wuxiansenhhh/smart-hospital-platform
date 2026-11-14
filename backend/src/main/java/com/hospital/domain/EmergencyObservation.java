package com.hospital.domain;

import com.hospital.domain.enums.ObservationStatus;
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
 * 急诊留观记录：关联就诊，留观床位、入观/出观时间、留观病程。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_observation")
public class EmergencyObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "obs_no", unique = true, nullable = false, length = 32)
    private String obsNo;

    @Column(name = "visit_id", nullable = false)
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    /** 留观床号 */
    @Column(name = "bed_no", length = 16)
    private String bedNo;

    /** 留观诊断 */
    @Column(name = "obs_diagnosis", length = 1000)
    private String obsDiagnosis;

    /** 留观病程记录 */
    @Column(name = "obs_progress", length = 4000)
    private String obsProgress;

    @Column(name = "admit_time", nullable = false, updatable = false)
    private LocalDateTime admitTime;

    @Column(name = "discharge_time")
    private LocalDateTime dischargeTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ObservationStatus status = ObservationStatus.OBSERVING;

    /** 离观去向 */
    @Column(name = "discharge_destination", length = 255)
    private String dischargeDestination;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (admitTime == null) {
            admitTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;
}
