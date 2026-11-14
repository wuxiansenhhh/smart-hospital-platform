package com.hospital.domain;

import com.hospital.domain.enums.AsaStatus;
import com.hospital.domain.enums.AnesthesiaType;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.domain.enums.WoundClass;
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
 * 手术记录（排程 + 术中/术后记录主表）：关联申请单、手术团队、麻醉团队、
 * 术前/术后诊断、手术经过、术中出血输血尿量、切口分级。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "surgery")
public class Surgery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "surgery_no", unique = true, nullable = false, length = 32)
    private String surgeryNo;

    @Column(name = "apply_id", nullable = false)
    private Long applyId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(name = "dept_name", nullable = false, length = 32)
    private String deptName;

    // ---- 手术团队 ----
    @Column(name = "surgeon_id", nullable = false)
    private Long surgeonId;

    @Column(name = "surgeon_name", nullable = false, length = 32)
    private String surgeonName;

    @Column(name = "assistant_id")
    private Long assistantId;

    @Column(name = "assistant_name", length = 32)
    private String assistantName;

    @Column(name = "anesthesiologist_id")
    private Long anesthesiologistId;

    @Column(name = "anesthesiologist_name", length = 32)
    private String anesthesiologistName;

    @Column(name = "scrub_nurse_id")
    private Long scrubNurseId;

    @Column(name = "scrub_nurse_name", length = 32)
    private String scrubNurseName;

    @Column(name = "circulating_nurse_id")
    private Long circulatingNurseId;

    @Column(name = "circulating_nurse_name", length = 32)
    private String circulatingNurseName;

    // ---- 手术室与排程 ----
    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Column(name = "room_no", nullable = false, length = 16)
    private String roomNo;

    @Column(name = "scheduled_start")
    private LocalDateTime scheduledStart;

    @Column(name = "actual_start")
    private LocalDateTime actualStart;

    @Column(name = "actual_end")
    private LocalDateTime actualEnd;

    // ---- 术中/术后记录 ----
    /** 实施手术名称 */
    @Column(name = "procedure_name", nullable = false, length = 200)
    private String procedureName;

    @Enumerated(EnumType.STRING)
    @Column(name = "anesthesia_type", length = 16)
    private AnesthesiaType anesthesiaType;

    @Enumerated(EnumType.STRING)
    @Column(name = "asa_status", length = 4)
    private AsaStatus asaStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "wound_class", length = 20)
    private WoundClass woundClass;

    /** 术前诊断 */
    @Column(name = "pre_op_diagnosis", nullable = false, length = 200)
    private String preOpDiagnosis;

    /** 术后诊断 */
    @Column(name = "post_op_diagnosis", length = 200)
    private String postOpDiagnosis;

    /** 手术经过 */
    @Column(name = "procedure_detail", length = 2000)
    private String procedureDetail;

    /** 术中 findings */
    @Column(name = "findings", length = 1000)
    private String findings;

    /** 出血量 ml */
    @Column(name = "blood_loss")
    private Integer bloodLoss;

    /** 输血量 ml */
    @Column(name = "blood_transfusion")
    private Integer bloodTransfusion;

    /** 尿量 ml */
    @Column(name = "urine_output")
    private Integer urineOutput;

    /** 标本送检 */
    @Column(name = "specimen", length = 500)
    private String specimen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SurgeryStatus status = SurgeryStatus.SCHEDULED;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    // ---- 手术安全核查（三方签字） ----
    /** 主刀医生是否已签字（患者识别/手术部位确认） */
    @Column(name = "surgeon_checked")
    private Boolean surgeonChecked = false;

    @Column(name = "surgeon_check_time")
    private LocalDateTime surgeonCheckTime;

    @Column(name = "surgeon_check_by")
    private Long surgeonCheckBy;

    /** 麻醉医生是否已签字 */
    @Column(name = "anesthesiologist_checked")
    private Boolean anesthesiologistChecked = false;

    @Column(name = "anesthesiologist_check_time")
    private LocalDateTime anesthesiologistCheckTime;

    @Column(name = "anesthesiologist_check_by")
    private Long anesthesiologistCheckBy;

    /** 巡回护士是否已签字 */
    @Column(name = "nurse_checked")
    private Boolean nurseChecked = false;

    @Column(name = "nurse_check_time")
    private LocalDateTime nurseCheckTime;

    @Column(name = "nurse_check_by")
    private Long nurseCheckBy;

    /** 三方全部签字完成 */
    @Column(name = "safety_check_done")
    private Boolean safetyCheckDone = false;

    @Column(name = "safety_check_time")
    private LocalDateTime safetyCheckTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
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
}
