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
 * 检验结果（LIS 单项目结果，支持危急值标志）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "lab_result")
public class LabResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "specimen_id")
    private Long specimenId;

    @Column(name = "test_item", nullable = false, length = 100)
    private String testItem;

    @Column(name = "result_value", nullable = false, length = 50)
    private String resultValue;

    @Column(length = 20)
    private String unit;

    @Column(name = "reference_range", length = 50)
    private String referenceRange;

    /** H标（偏高）/ L标（偏低）/ 空（正常） */
    @Column(name = "flag", length = 5)
    private String flag;

    @Column(name = "is_critical")
    private Boolean isCritical = false;

    @Column(name = "critical_alert_sent")
    private Boolean criticalAlertSent = false;

    @Column(name = "result_time")
    private LocalDateTime resultTime;

    @Column(name = "result_by", length = 100)
    private String resultBy;

    /** PENDING / REVIEWED / RELEASED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
