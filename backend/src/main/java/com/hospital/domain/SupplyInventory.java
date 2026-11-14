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
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 耗材批次库存（支持批次号 / 效期管理）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "supply_inventory")
public class SupplyInventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "supply_id", nullable = false)
    private Long supplyId;

    @Column(name = "supply_name", length = 100)
    private String supplyName;

    /** 入库批次号 */
    @Column(name = "batch_no", length = 64)
    private String batchNo;

    /** 有效期 */
    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    /** 当前库存数量 */
    @Column(nullable = false)
    private Integer quantity = 0;

    /** 入库总量 */
    @Column(name = "total_in")
    private Integer totalIn = 0;

    /** 入库单号 */
    @Column(name = "inbound_no", length = 32)
    private String inboundNo;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (quantity == null) quantity = 0;
        if (totalIn == null) totalIn = 0;
    }
}
