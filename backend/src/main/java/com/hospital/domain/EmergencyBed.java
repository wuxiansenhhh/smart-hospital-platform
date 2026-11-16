package com.hospital.domain;

import com.hospital.domain.enums.EmergencyBedOperationalStatus;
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
import javax.persistence.PreUpdate;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * 急诊床位资源：长期存在的床位本身，与患者无关。
 *
 * <p>占用不落库，由 emergency_observation 的有效在观记录推导；
 * 本实体只存储人工决策的运营状态（AVAILABLE / CLEANING / OUT_OF_SERVICE）。</p>
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_bed")
public class EmergencyBed {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 演示编号，如 OBS-29-01 */
    @Column(name = "bed_no", unique = true, nullable = false, length = 16)
    private String bedNo;

    /** 床位类型：本阶段固定 OBSERVATION */
    @Column(name = "bed_type", nullable = false, length = 16)
    private String bedType = "OBSERVATION";

    /** 急诊区域编码：本阶段固定 ED-OBS */
    @Column(name = "area_code", nullable = false, length = 16)
    private String areaCode = "ED-OBS";

    /** 三维空间房间标识，如 f1-r29；仅空间侧标识，不是业务房间号 */
    @Column(name = "scene_room_id", nullable = false, length = 16)
    private String sceneRoomId;

    /** 三维空间床位标识，如 b29-01；三维与业务的唯一锚点 */
    @Column(name = "scene_bed_id", unique = true, nullable = false, length = 16)
    private String sceneBedId;

    /** 运营状态（显式存储，不含 OCCUPIED） */
    @Enumerated(EnumType.STRING)
    @Column(name = "operational_status", nullable = false, length = 16)
    private EmergencyBedOperationalStatus operationalStatus = EmergencyBedOperationalStatus.AVAILABLE;

    /** 停用 / 清洁原因 */
    @Column(name = "status_reason", length = 255)
    private String statusReason;

    /** 仅记录运营状态的最近变更时间，不代表变成 OCCUPIED 的时间 */
    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;

    /** 该床位资源是否为演示资源；默认 false，6.2C 的演示 Seeder 显式写入 true（与 §10.1 DEFAULT FALSE 一致） */
    @Column(name = "demo_data", nullable = false)
    private Boolean demoData = Boolean.FALSE;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
