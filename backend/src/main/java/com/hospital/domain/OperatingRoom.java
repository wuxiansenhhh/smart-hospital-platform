package com.hospital.domain;

import com.hospital.domain.enums.RoomStatus;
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
 * 手术室：编号/名称/所属科室/层流级别/状态/当前台次手术。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "operating_room")
public class OperatingRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_no", nullable = false, unique = true, length = 16)
    private String roomNo;

    @Column(name = "room_name", nullable = false, length = 32)
    private String roomName;

    @Column(name = "dept_id")
    private Long deptId;

    @Column(name = "dept_name", length = 32)
    private String deptName;

    /** 层流级别：百级/千级/万级/普通 */
    @Column(name = "laminar_flow", length = 16)
    private String laminarFlow;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RoomStatus status = RoomStatus.IDLE;

    /** 当前使用手术 ID（空闲为 null） */
    @Column(name = "current_surgery_id")
    private Long currentSurgeryId;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
