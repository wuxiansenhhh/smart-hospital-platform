package com.hospital.repository;

import com.hospital.domain.Appointment;
import com.hospital.domain.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    boolean existsByScheduleIdAndStatus(Long scheduleId, AppointmentStatus status);

    /** 同一患者对同一号源是否已存在有效预约（重复挂号校验）。 */
    boolean existsByPatientIdAndScheduleIdAndStatus(Long patientId, Long scheduleId, AppointmentStatus status);

    Optional<Appointment> findByAppointmentNo(String appointmentNo);

    /** 某日全部预约（按时段+序号排序，工作台今日患者用）。 */
    List<Appointment> findByVisitDateAndStatusOrderByTimeSlotAscSeqNoAsc(LocalDate visitDate, AppointmentStatus status);

    /** 某日某医生的预约。 */
    List<Appointment> findByVisitDateAndDoctorIdAndStatusOrderByTimeSlotAscSeqNoAsc(
            LocalDate visitDate, Long doctorId, AppointmentStatus status);

    /** 某日全部预约（不限状态）。 */
    List<Appointment> findByVisitDate(LocalDate visitDate);

    /** 日期区间预约（趋势统计）。 */
    List<Appointment> findByVisitDateBetween(LocalDate start, LocalDate end);
}
