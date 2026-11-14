package com.hospital.repository;

import com.hospital.domain.Schedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    /** 按医生 + 日期范围查询号源（升序）。 */
    List<Schedule> findByDoctorIdAndVisitDateBetweenOrderByVisitDateAscTimeSlotAsc(
            Long doctorId, LocalDate from, LocalDate to);

    /** 按科室 + 日期查询号源。 */
    List<Schedule> findByDeptIdAndVisitDate(Long deptId, LocalDate visitDate);

    /** 全院按日期查询号源（排班管理用）。 */
    List<Schedule> findByVisitDateOrderByTimeSlotAsc(LocalDate visitDate);
}
