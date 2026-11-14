package com.hospital.domain;

import com.hospital.domain.enums.RequisitionStatus;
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
import java.util.List;

/**
 * 药房请领单：药房向药库申请领药（申请→审核→出库）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "drug_requisition")
public class DrugRequisition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requisition_no", unique = true, nullable = false, length = 32)
    private String requisitionNo;

    @Column(name = "request_dept_id")
    private Long requestDeptId;

    @Column(name = "request_dept_name", length = 32)
    private String requestDeptName;

    @Column(name = "applicant_id")
    private Long applicantId;

    @Column(name = "applicant_name", length = 32)
    private String applicantName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequisitionStatus status = RequisitionStatus.REQUESTED;

    @Column(name = "apply_time", nullable = false, updatable = false)
    private LocalDateTime applyTime;

    @Column(name = "audit_time")
    private LocalDateTime auditTime;

    @Column(name = "auditor_name", length = 32)
    private String auditorName;

    @Column(name = "issue_time")
    private LocalDateTime issueTime;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (applyTime == null) {
            applyTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    @Transient
    private List<DrugRequisitionItem> items;
}
