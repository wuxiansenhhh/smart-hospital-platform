package com.hospital.domain;

import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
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
import java.time.LocalDateTime;

/**
 * 急诊床位资源状态日志：记录资源侧的运营动作（分配 / 释放 / 清洁 / 停用 / 恢复）。
 *
 * <p>不存患者任何字段，observationId 仅用于回溯业务动作。</p>
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_bed_status_log")
public class EmergencyBedStatusLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联 emergency_bed.id */
    @Column(name = "bed_id", nullable = false)
    private Long bedId;

    /** 冗余快照，便于日志可读 */
    @Column(name = "scene_bed_id", nullable = false, length = 16)
    private String sceneBedId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 24)
    private EmergencyBedEventType eventType;

    /** 展示态：AVAILABLE / OCCUPIED / CLEANING / OUT_OF_SERVICE */
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 16)
    private EmergencyBedDisplayStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 16)
    private EmergencyBedDisplayStatus toStatus;

    /** ASSIGNED / RELEASED 时非空 */
    @Column(name = "observation_id")
    private Long observationId;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "operator_id")
    private Long operatorId;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @PrePersist
    void prePersist() {
        if (changedAt == null) {
            changedAt = LocalDateTime.now();
        }
    }
}
