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
import java.time.LocalDateTime;

/**
 * 医院统一事件中心：所有业务状态变化都沉淀为一条事件（eventId/eventType/entityType/entityId/patientId/departmentId/locationId/timestamp/severity/source/payload）。
 * 数字孪生、IOC、告警、AI 共同消费该事件流，形成"业务变化 → 事件 → 空间/状态/告警联动"。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "hospital_event")
public class HospitalEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_no", unique = true, nullable = false, length = 32)
    private String eventNo;

    /** 事件类型，如 PATIENT_ADMITTED / EXAM_COMPLETED / EQUIPMENT_FAULT / LOW_STOCK */
    @Column(name = "event_type", nullable = false, length = 32)
    private String eventType;

    /** 业务对象类型：patient / bed / equipment / exam / surgery / drug / room */
    @Column(name = "entity_type", length = 32)
    private String entityType;

    @Column(name = "entity_id", length = 64)
    private String entityId;

    @Column(name = "patient_id")
    private Long patientId;

    @Column(name = "department_id")
    private Long departmentId;

    /** 空间定位：buildingId/floor/location */
    @Column(name = "building_id", length = 32)
    private String buildingId;

    @Column
    private Integer floor;

    @Column(length = 64)
    private String location;

    /** 事件严重度：info / warning / critical */
    @Column(nullable = false, length = 12)
    private String severity = "info";

    /** 数据来源：HIS / LIS / PACS / SIMULATION / AI */
    @Column(length = 20)
    private String source = "HIS";

    @Column(nullable = false)
    private LocalDateTime timestamp;

    /** 事件摘要（展示用） */
    @Column(nullable = false, length = 200)
    private String summary;

    /** 附加 JSON 载荷 */
    @Column(name = "payload", length = 2000)
    private String payload;

    @PrePersist
    void prePersist() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
    }
}
