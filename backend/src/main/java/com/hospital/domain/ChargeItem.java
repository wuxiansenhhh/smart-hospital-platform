package com.hospital.domain;

import com.hospital.domain.enums.ChargeStatus;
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
 * 费用明细项：挂号费/药费/检查费等，随业务自动生成。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "charge_item")
public class ChargeItem {

    /** 费用类别 */
    public static final String CAT_REGISTRATION = "REGISTRATION";
    public static final String CAT_DRUG = "DRUG";
    public static final String CAT_EXAM = "EXAM";
    public static final String CAT_TREATMENT = "TREATMENT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "visit_id")
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    /** 类别：REGISTRATION/DRUG/EXAM/TREATMENT */
    @Column(name = "category", nullable = false, length = 20)
    private String category;

    /** 项目名称 */
    @Column(name = "item_name", nullable = false, length = 100)
    private String itemName;

    /** 关联业务单号（预约号/处方号/检查单号） */
    @Column(name = "biz_no", length = 32)
    private String bizNo;

    @Column(precision = 10, scale = 2, nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ChargeStatus status = ChargeStatus.UNPAID;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
