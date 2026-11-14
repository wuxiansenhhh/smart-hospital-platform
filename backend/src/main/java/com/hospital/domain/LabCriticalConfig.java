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
 * 危急值阈值配置（检验项目级）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "lab_critical_config")
public class LabCriticalConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "test_item", nullable = false, length = 100)
    private String testItem;

    @Column(name = "low_threshold", precision = 20, scale = 4)
    private BigDecimal lowThreshold;

    @Column(name = "high_threshold", precision = 20, scale = 4)
    private BigDecimal highThreshold;

    @Column(length = 20)
    private String unit;

    @Column(name = "notification_recipients", length = 500)
    private String notificationRecipients;

    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
