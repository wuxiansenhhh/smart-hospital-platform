package com.hospital.domain;

import com.hospital.domain.enums.PrescriptionStatus;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.OneToMany;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 门诊电子处方（含明细）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "prescription")
public class Prescription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "prescription_no", unique = true, nullable = false, length = 32)
    private String prescriptionNo;

    @Column(name = "visit_id")
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PrescriptionStatus status = PrescriptionStatus.CREATED;

    /** 药品总金额 */
    @Column(name = "total_amount", precision = 10, scale = 2)
    private BigDecimal totalAmount;

    /** 合理用药审核结果（JSON：问题列表） */
    @Lob
    @Column(name = "review_notes", columnDefinition = "TEXT")
    private String reviewNotes;

    /** 是否互联网医院在线处方 */
    @Column(name = "is_online")
    private Boolean isOnline = false;

    /** 关联的线上问诊会话 ID */
    @Column(name = "consult_session_id")
    private Long consultSessionId;

    /** 临床诊断 */
    @Column(length = 200)
    private String diagnosis;

    /** 审核药师 */
    @Column(name = "review_by", length = 50)
    private String reviewBy;

    /** 审核时间 */
    @Column(name = "review_at")
    private LocalDateTime reviewAt;

    /** 缴费时间 */
    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /** 发药时间 */
    @Column(name = "dispensed_at")
    private LocalDateTime dispensedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    @OneToMany(mappedBy = "prescription", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PrescriptionItem> items = new ArrayList<>();

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String doctorName;

    @Transient
    private String deptName;
}
