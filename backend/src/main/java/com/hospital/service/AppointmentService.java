package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Appointment;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.Patient;
import com.hospital.domain.Schedule;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.PayStatus;
import com.hospital.dto.AppointmentCreateRequest;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 预约/挂号服务。
 *
 * <p>核心流程：校验号源 → 校验患者 → 重复挂号校验 → 生成预约号与序号 → 扣减号源 → 落库。</p>
 * <p>Phase 1 简化：号源扣减在事务内进行，未加悲观锁；高并发场景需升级为分布式锁或乐观锁。</p>
 */
@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final ScheduleRepository scheduleRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;
    private final ChargeItemRepository chargeItemRepository;

    @Transactional
    public Appointment create(AppointmentCreateRequest req) {
        Schedule schedule = scheduleRepository.findById(req.getScheduleId())
                .orElseThrow(() -> new BusinessException(404, "号源不存在"));
        if (schedule.getStatus() == null || schedule.getStatus() != 1) {
            throw new BusinessException("该号源已停约");
        }
        if (schedule.getVisitDate().isBefore(LocalDate.now())) {
            throw new BusinessException("号源就诊日期已过期");
        }
        if (schedule.getBookedCount() >= schedule.getTotalQuota()) {
            throw new BusinessException("号源已约满");
        }

        Patient patient = patientRepository.findById(req.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));

        if (appointmentRepository.existsByPatientIdAndScheduleIdAndStatus(
                patient.getId(), schedule.getId(), AppointmentStatus.BOOKED)) {
            throw new BusinessException("该患者对此号源已存在有效预约，请勿重复挂号");
        }

        Appointment appt = new Appointment();
        appt.setPatientId(patient.getId());
        appt.setScheduleId(schedule.getId());
        appt.setDoctorId(schedule.getDoctorId());
        appt.setDeptId(schedule.getDeptId());
        appt.setVisitDate(schedule.getVisitDate());
        appt.setTimeSlot(schedule.getTimeSlot());
        appt.setSeqNo(schedule.getBookedCount() + 1);
        appt.setFee(schedule.getFee());
        appt.setStatus(AppointmentStatus.BOOKED);
        appt.setPayStatus(PayStatus.UNPAID);
        appt.setAppointmentNo(generateAppointmentNo(schedule, appt.getSeqNo()));

        schedule.setBookedCount(schedule.getBookedCount() + 1);
        scheduleRepository.save(schedule);

        appointmentRepository.save(appt);

        // 生成挂号费（待缴，收费处统一结算）
        ChargeItem charge = new ChargeItem();
        charge.setPatientId(patient.getId());
        charge.setCategory(ChargeItem.CAT_REGISTRATION);
        charge.setItemName("挂号费·" + departmentRepository.findById(schedule.getDeptId())
                .map(Department::getName).orElse("") + "·"
                + doctorRepository.findById(schedule.getDoctorId())
                .map(Doctor::getName).orElse(""));
        charge.setBizNo(appt.getAppointmentNo());
        charge.setAmount(schedule.getFee() == null ? java.math.BigDecimal.ZERO : schedule.getFee());
        charge.setStatus(ChargeStatus.UNPAID);
        chargeItemRepository.save(charge);

        fillNames(appt);
        return appt;
    }

    @Transactional(readOnly = true)
    public Appointment get(Long id) {
        Appointment a = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "预约不存在"));
        fillNames(a);
        return a;
    }

    @Transactional(readOnly = true)
    public List<Appointment> listByPatient(Long patientId) {
        return appointmentRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    /**
     * 今日患者列表（医生工作台）：按日期+状态查询，可按医生过滤。
     */
    @Transactional(readOnly = true)
    public List<Appointment> listToday(Long doctorId, AppointmentStatus status) {
        LocalDate today = LocalDate.now();
        List<Appointment> list = (doctorId != null)
                ? appointmentRepository.findByVisitDateAndDoctorIdAndStatusOrderByTimeSlotAscSeqNoAsc(today, doctorId, status)
                : appointmentRepository.findByVisitDateAndStatusOrderByTimeSlotAscSeqNoAsc(today, status);
        return list.stream().peek(this::fillNames).collect(Collectors.toList());
    }

    @Transactional
    public boolean cancel(Long id) {
        Appointment a = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "预约不存在"));
        if (a.getStatus() != AppointmentStatus.BOOKED) {
            throw new BusinessException("仅「已预约」状态可取消");
        }
        a.setStatus(AppointmentStatus.CANCELLED);
        appointmentRepository.save(a);
        // 回退号源
        scheduleRepository.findById(a.getScheduleId()).ifPresent(s -> {
            s.setBookedCount(Math.max(0, s.getBookedCount() - 1));
            scheduleRepository.save(s);
        });
        return true;
    }

    /** 填充关联名称（瞬时字段，不入库）。 */
    private void fillNames(Appointment a) {
        patientRepository.findById(a.getPatientId()).ifPresent(p -> {
            a.setPatientName(p.getName());
            a.setEcgFilePath(p.getEcgFilePath());
        });
        doctorRepository.findById(a.getDoctorId()).ifPresent(d -> a.setDoctorName(d.getName()));
        departmentRepository.findById(a.getDeptId()).ifPresent(d -> a.setDeptName(d.getName()));
    }

    /** 预约号：A + yyyyMMdd + 号源ID后4位 + 序号3位。 */
    private String generateAppointmentNo(Schedule schedule, int seq) {
        return "A" + schedule.getVisitDate().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", schedule.getId() % 10000)
                + String.format("%03d", seq);
    }
}
