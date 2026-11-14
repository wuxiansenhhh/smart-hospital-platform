package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/**
 * 药房请领单明细：药品/申请数/审核数/实发数/出库批次。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "drug_requisition_item")
public class DrugRequisitionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requisition_id", nullable = false)
    private Long requisitionId;

    @Column(name = "drug_id", nullable = false)
    private Long drugId;

    @Column(nullable = false, length = 32)
    private String drugCode;

    @Column(nullable = false, length = 100)
    private String drugName;

    @Column(length = 60)
    private String spec;

    @Column(length = 20)
    private String unit;

    /** 申请数量 */
    @Column(nullable = false)
    private Integer quantity;

    /** 审核数量 */
    @Column(name = "approved_quantity")
    private Integer approvedQuantity;

    /** 实发数量 */
    @Column(name = "issued_quantity")
    private Integer issuedQuantity;

    /** 出库批次号 */
    @Column(name = "batch_no", length = 32)
    private String batchNo;
}
