package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Appointment;
import com.hospital.domain.Patient;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.VisitStatus;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 就诊服务：从预约开始一次就诊（挂号 → 接诊），并管理就诊生命周期。
 */
@Service
@RequiredArgsConstructor
public class VisitService {

    private final VisitRepository visitRepository;
    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;

    /**
     * 接诊：校验预约有效后创建就诊记录，并将预约置为「已就诊」。
     */
    @Transactional
    public Visit start(Long appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new BusinessException(404, "预约不存在"));
        if (appt.getStatus() != AppointmentStatus.BOOKED) {
            throw new BusinessException("仅「已预约」状态可开始就诊，当前状态：" + appt.getStatus());
        }

        Visit visit = new Visit();
        visit.setAppointmentId(appt.getId());
        visit.setPatientId(appt.getPatientId());
        visit.setDoctorId(appt.getDoctorId());
        visit.setDeptId(appt.getDeptId());
        visit.setVisitNo(generateVisitNo());
        visit.setStatus(VisitStatus.IN_PROGRESS);
        visitRepository.save(visit);

        appt.setStatus(AppointmentStatus.VISITED);
        appointmentRepository.save(appt);

        fillNames(visit);
        return visit;
    }

    /**
     * 结束就诊（未保存病历直接结束时也可调用，病历保存时会自动结束）。
     */
    @Transactional
    public Visit complete(Long id) {
        Visit visit = visitRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));
        if (visit.getStatus() == VisitStatus.COMPLETED) {
            throw new BusinessException("该就诊已完成，请勿重复操作");
        }
        visit.setStatus(VisitStatus.COMPLETED);
        visit.setEndedAt(LocalDateTime.now());
        visitRepository.save(visit);
        fillNames(visit);
        return visit;
    }

    @Transactional(readOnly = true)
    public Visit get(Long id) {
        Visit visit = visitRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));
        fillNames(visit);
        return visit;
    }

    @Transactional(readOnly = true)
    public List<Visit> listByPatient(Long patientId) {
        return visitRepository.findByPatientIdOrderByStartedAtDesc(patientId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 就诊号：V + yyyyMMddHHmmss + 3位随机。 */
    private String generateVisitNo() {
        return "V" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    /** 填充关联名称（瞬时字段，不入库）。 */
    private void fillNames(Visit v) {
        patientRepository.findById(v.getPatientId()).ifPresent(p -> v.setPatientName(p.getName()));
        doctorRepository.findById(v.getDoctorId()).ifPresent(d -> v.setDoctorName(d.getName()));
        departmentRepository.findById(v.getDeptId()).ifPresent(d -> v.setDeptName(d.getName()));
    }
}
