package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 药品批次库存：批号/生产日期/效期/数量/进价/供应商/库位。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "drug_stock")
public class DrugStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_no", unique = true, nullable = false, length = 32)
    private String stockNo;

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

    @Column(name = "batch_no", nullable = false, length = 32)
    private String batchNo;

    @Column(name = "production_date")
    private LocalDate productionDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(nullable = false)
    private Integer quantity = 0;

    @Column(name = "purchase_price", precision = 12, scale = 4)
    private BigDecimal purchasePrice;

    @Column(name = "retail_price", precision = 10, scale = 2)
    private BigDecimal retailPrice;

    @Column(length = 100)
    private String supplier;

    /** 仓库：药库/药房 */
    @Column(nullable = false, length = 20)
    private String warehouse = "药库";

    @Column(length = 32)
    private String location;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /** 近效期（效期 < 今日 + 180 天 且未过期） */
    @Transient
    private Boolean nearExpiry;

    /** 已过期 */
    @Transient
    private Boolean expired;
}
