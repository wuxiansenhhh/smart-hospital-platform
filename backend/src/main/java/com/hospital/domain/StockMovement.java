package com.hospital.domain;

import com.hospital.domain.enums.StockMovementType;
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
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 药库库存流水：入库/出库/盘点/退货。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "stock_movement")
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "movement_no", unique = true, nullable = false, length = 32)
    private String movementNo;

    @Column(name = "drug_id", nullable = false)
    private Long drugId;

    @Column(nullable = false, length = 32)
    private String drugCode;

    @Column(nullable = false, length = 100)
    private String drugName;

    @Column(name = "batch_no", length = 32)
    private String batchNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StockMovementType type;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", precision = 12, scale = 4)
    private BigDecimal unitPrice;

    @Column(precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "operator_id")
    private Long operatorId;

    @Column(name = "operator_name", length = 32)
    private String operatorName;

    /** 对方：供应商名 / 药房名 */
    @Column(name = "counterparty", length = 100)
    private String counterparty;

    @Column(name = "requisition_id")
    private Long requisitionId;

    @Column(name = "movement_time", nullable = false, updatable = false)
    private LocalDateTime movementTime;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (movementTime == null) {
            movementTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
