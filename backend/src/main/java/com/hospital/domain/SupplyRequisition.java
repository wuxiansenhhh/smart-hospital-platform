package com.hospital.domain;

import com.hospital.domain.enums.RequisitionStatus;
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
import javax.persistence.OneToMany;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 耗材申领单（科室向库房申领）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "supply_requisition")
public class SupplyRequisition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "req_no", unique = true, length = 32)
    private String reqNo;

    @Column(name = "dept_id")
    private Long deptId;

    @Column(name = "dept_name", length = 32)
    private String deptName;

    @Column(name = "applicant_id")
    private Long applicantId;

    @Column(name = "applicant_name", length = 32)
    private String applicantName;

    @Column(name = "purpose", length = 200)
    private String purpose;

    @Column(name = "amount", precision = 10, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequisitionStatus status = RequisitionStatus.REQUESTED;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_time")
    private LocalDateTime approvedTime;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "requisition", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SupplyRequisitionItem> items = new ArrayList<>();

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
