package com.hospital.domain;

import com.hospital.domain.enums.OrderCategory;
import com.hospital.domain.enums.OrderStatus;
import com.hospital.domain.enums.OrderType;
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
 * 住院医嘱：长期/临时，药品/检查/治疗/护理，开立与停止全流程。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "inpatient_order")
public class InpatientOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", unique = true, nullable = false, length = 32)
    private String orderNo;

    @Column(name = "admission_id", nullable = false)
    private Long admissionId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 16)
    private OrderType orderType = OrderType.LONG_TERM;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 16)
    private OrderCategory category = OrderCategory.DRUG;

    /** 内容：药品名/项目名/护理措施 */
    @Column(nullable = false, length = 255)
    private String content;

    /** 药品类：用法/剂量/频次 */
    @Column(length = 32)
    private String usage;

    @Column(length = 32)
    private String dosage;

    @Column(length = 16)
    private String frequency;

    /** 天数（长期医嘱） */
    private Integer days;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "start_time", nullable = false, updatable = false)
    private LocalDateTime startTime;

    @Column(name = "stop_time")
    private LocalDateTime stopTime;

    /** 停止人（医生）ID */
    @Column(name = "stopped_by")
    private Long stoppedBy;

    /** 停止原因 */
    @Column(name = "stop_reason", length = 255)
    private String stopReason;

    /** 作废原因 */
    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    // ---- 护士执行流程 ----
    /** 校对人（护士）ID */
    @Column(name = "checked_by")
    private Long checkedBy;

    @Column(name = "checked_time")
    private LocalDateTime checkedTime;

    /** 执行人（护士）ID */
    @Column(name = "executed_by")
    private Long executedBy;

    @Column(name = "executed_time")
    private LocalDateTime executedTime;

    /** 实际执行数量（药品/治疗） */
    @Column(name = "executed_quantity")
    private Integer executedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OrderStatus status = OrderStatus.ACTIVE;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (startTime == null) {
            startTime = LocalDateTime.now();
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
    private String deptName;

    @Transient
    private String checkedByName;

    @Transient
    private String executedByName;
}
