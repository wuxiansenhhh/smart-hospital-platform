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
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 耗材 / 物资字典（SPD 主数据）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "supply")
public class Supply {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", unique = true, nullable = false, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** 类别：一次性耗材/植入类/试剂/办公耗材 */
    @Column(name = "category", length = 32)
    private String category;

    /** 规格型号 */
    @Column(name = "spec", length = 100)
    private String spec;

    /** 单位 */
    @Column(name = "unit", length = 16)
    private String unit;

    /** 单价 */
    @Column(name = "price", precision = 10, scale = 2)
    private BigDecimal price;

    /** 厂家 */
    @Column(name = "manufacturer", length = 100)
    private String manufacturer;

    /** 供应商 */
    @Column(name = "supplier", length = 100)
    private String supplier;

    /** 库房位置 */
    @Column(name = "location", length = 100)
    private String location;

    /** 最小库存（低于触发预警） */
    @Column(name = "min_stock")
    private Integer minStock = 10;

    /** 是否管理（1=启用） */
    @Column
    private Integer status = 1;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
