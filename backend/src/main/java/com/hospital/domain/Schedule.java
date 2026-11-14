package com.hospital.domain;

import com.hospital.domain.enums.TimeSlot;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 排班（号源）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "schedule")
public class Schedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(name = "visit_date", nullable = false)
    private LocalDate visitDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "time_slot", nullable = false, length = 16)
    private TimeSlot timeSlot;

    @Column(name = "total_quota", nullable = false)
    private Integer totalQuota;

    @Column(name = "booked_count", nullable = false)
    private Integer bookedCount = 0;

    @Column(name = "fee", precision = 10, scale = 2)
    private BigDecimal fee;

    /** 状态：1 可约，0 停约 */
    @Column(nullable = false)
    private Integer status = 1;

    /** 剩余号源（瞬时计算，不入库） */
    @Transient
    public Integer getAvailable() {
        return Math.max(0, totalQuota - bookedCount);
    }
}
