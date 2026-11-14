package com.hospital.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
import java.math.BigDecimal;

/**
 * 处方明细：药品 + 用法用量。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "prescription_item")
public class PrescriptionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @Column(name = "drug_id", nullable = false)
    private Long drugId;

    /** 药品名称快照 */
    @Column(name = "drug_name", nullable = false, length = 100)
    private String drugName;

    /** 规格/单位快照 */
    @Column(name = "drug_spec", length = 60)
    private String drugSpec;

    @Column(nullable = false)
    private Integer quantity;

    /** 用法：口服/静脉滴注/肌注 等 */
    @Column(length = 30)
    private String usage;

    /** 每次剂量，如 0.5g */
    @Column(name = "dosage", length = 30)
    private String dosage;

    /** 频次：qd/bid/tid/prn */
    @Column(length = 20)
    private String frequency;

    /** 疗程天数 */
    @Column(name = "days")
    private Integer days;

    /** 单价快照 */
    @Column(name = "unit_price", precision = 10, scale = 2, nullable = false)
    private BigDecimal unitPrice;

    /** 小计金额 */
    @Column(name = "amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal amount;
}
