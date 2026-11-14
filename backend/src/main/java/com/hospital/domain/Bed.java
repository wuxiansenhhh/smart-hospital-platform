package com.hospital.domain;

import com.hospital.domain.enums.BedStatus;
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
import javax.persistence.Transient;
import java.time.LocalDateTime;

/**
 * 住院床位：病区/科室/床号/状态/占用患者。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "bed")
public class Bed {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bed_no", nullable = false, unique = true, length = 16)
    private String bedNo;

    @Column(name = "ward_name", nullable = false, length = 32)
    private String wardName;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(name = "dept_name", nullable = false, length = 32)
    private String deptName;

    /** 性别限制：0 不限 / 1 男 / 2 女 */
    @Column(name = "gender_limit", nullable = false)
    private Integer genderLimit = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BedStatus status = BedStatus.EMPTY;

    /** 当前占用患者 ID（空床为 null） */
    @Column(name = "occupied_by")
    private Long occupiedBy;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;
}
