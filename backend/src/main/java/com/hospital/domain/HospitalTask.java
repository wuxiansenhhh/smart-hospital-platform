package com.hospital.domain;

import com.hospital.domain.enums.TaskStatus;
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
 * 医院统一任务中心：告警发生后生成可派单、可处理、可关闭的任务，形成"发现→派单→处理→关闭"闭环。
 * 任务通过 sourceAlertNo 关联来源告警，关闭任务时同步关闭告警。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "hospital_task")
public class HospitalTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_no", unique = true, nullable = false, length = 32)
    private String taskNo;

    /** 任务类型：maintenance/clinical/bed/emergency/fire/security/energy/logistics/drug/facility */
    @Column(nullable = false, length = 20)
    private String type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String description;

    /** 优先级：P1/P2/P3/P4 */
    @Column(nullable = false, length = 4)
    private String priority = "P3";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TaskStatus status = TaskStatus.PENDING;

    /** 来源告警编号（任务闭环与告警闭环联动） */
    @Column(name = "source_alert_no", length = 32)
    private String sourceAlertNo;

    // ---- 空间定位 ----
    @Column(name = "building_id", length = 32)
    private String buildingId;

    @Column
    private Integer floor;

    @Column(length = 64)
    private String location;

    /** 关联业务实体 ID（如设备编号/床位号） */
    @Column(name = "target_entity_id", length = 64)
    private String targetEntityId;

    /** 处理人 */
    @Column(length = 50)
    private String assignee;

    /** 派单人 */
    @Column(name = "created_by", length = 50)
    private String createdBy;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    /** 关闭原因 */
    @Column(name = "close_reason", length = 500)
    private String closeReason;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
