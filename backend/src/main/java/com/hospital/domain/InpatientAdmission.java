package com.hospital.domain;

import com.hospital.domain.enums.AdmissionStatus;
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
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 住院入院记录：患者、科室、医生、床位、押金、入院/出院诊断与时间。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "inpatient_admission")
public class InpatientAdmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admission_no", unique = true, nullable = false, length = 32)
    private String admissionNo;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "bed_id")
    private Long bedId;

    @Column(name = "admission_time", nullable = false, updatable = false)
    private LocalDateTime admissionTime;

    @Column(name = "admission_diagnosis", nullable = false, length = 255)
    private String admissionDiagnosis;

    @Column(name = "deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal deposit = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AdmissionStatus status = AdmissionStatus.ADMITTED;

    @Column(name = "discharge_time")
    private LocalDateTime dischargeTime;

    @Column(name = "discharge_diagnosis", length = 255)
    private String dischargeDiagnosis;

    @Column(name = "discharge_summary", length = 2000)
    private String dischargeSummary;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (admissionTime == null) {
            admissionTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String deptName;

    @Transient
    private String doctorName;

    @Transient
    private String bedNo;

    @Transient
    private String wardName;
}
