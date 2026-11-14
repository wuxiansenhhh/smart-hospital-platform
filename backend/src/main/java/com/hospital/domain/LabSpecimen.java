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
import javax.persistence.Transient;
import java.time.LocalDateTime;

/**
 * 检验标本（LIS 标本管理）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "lab_specimen")
public class LabSpecimen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    /** 标本类型: BLOOD/URINE/STOOL/CSF/SPUTUM/OTHER */
    @Column(name = "specimen_type", nullable = false, length = 20)
    private String specimenType;

    @Column(name = "specimen_code", nullable = false, unique = true, length = 50)
    private String specimenCode;

    @Column(name = "collection_time")
    private LocalDateTime collectionTime;

    @Column(name = "collection_person", length = 100)
    private String collectionPerson;

    @Column(name = "receive_time")
    private LocalDateTime receiveTime;

    @Column(name = "receive_person", length = 100)
    private String receivePerson;

    /** COLLECTED/RECEIVED/REJECTED/IN_PROGRESS/COMPLETED */
    @Column(nullable = false, length = 20)
    private String status = "COLLECTED";

    @Column(name = "reject_reason", length = 200)
    private String rejectReason;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    @Transient
    private String patientName;

    @Transient
    private String itemName;
}
