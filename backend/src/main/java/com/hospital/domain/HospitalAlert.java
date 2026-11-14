package com.hospital.domain;

import com.hospital.domain.enums.AlertLevel;
import com.hospital.domain.enums.AlertStatus;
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
 * 医院统一告警中心：临床/设备/床位/急诊/消防/安防/能源/物流/药品/后勤 十类告警，
 * 支持空间定位（buildingId/floor/location/targetRoomId）+ 闭环处理（待处理→处理中→已处理→已关闭）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "hospital_alert")
public class HospitalAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alert_no", unique = true, nullable = false, length = 32)
    private String alertNo;

    /** 告警类型：clinical/equipment/bed/emergency/fire/security/energy/logistics/drug/facility */
    @Column(nullable = false, length = 20)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private AlertLevel level;

    @Column(nullable = false, length = 200)
    private String message;

    // ---- 空间定位 ----
    @Column(name = "building_id", length = 32)
    private String buildingId;

    @Column
    private Integer floor;

    @Column(length = 64)
    private String location;

    @Column(name = "target_room_id", length = 32)
    private String targetRoomId;

    /** 关联业务实体 ID（如设备/床位/患者） */
    @Column(name = "target_entity_id", length = 64)
    private String targetEntityId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AlertStatus status = AlertStatus.PENDING;

    /** 处理人 */
    @Column(length = 50)
    private String handler;

    /** 处理备注 */
    @Column(name = "handle_note", length = 500)
    private String handleNote;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
