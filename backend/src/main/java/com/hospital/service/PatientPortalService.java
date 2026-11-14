package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Appointment;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.Patient;
import com.hospital.domain.Prescription;
import com.hospital.domain.User;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 患者移动端服务：以患者视角聚合「我的」数据（信息/预约/报告/处方/缴费）。
 */
@Service
@RequiredArgsConstructor
public class PatientPortalService {

    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final ExamRequestRepository examRequestRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ChargeItemRepository chargeItemRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;

    /** 根据登录 userId 解析当前患者。 */
    private Patient resolvePatient(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(404, "用户不存在"));
        if (user.getPatientId() == null) {
            throw new BusinessException(403, "当前账号非患者");
        }
        return patientRepository.findById(user.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者档案不存在"));
    }

    /** 我的信息（脱敏）。 */
    public Patient me(Long userId) {
        Patient p = resolvePatient(userId);
        p.setIdCard(PatientService.maskIdCard(p.getIdCard()));
        p.setPhone(PatientService.maskPhone(p.getPhone()));
        return p;
    }

    /** 我的预约（含医生/科室名）。 */
    public List<Appointment> myAppointments(Long userId) {
        Long pid = resolvePatient(userId).getId();
        List<Appointment> list = appointmentRepository.findByPatientIdOrderByCreatedAtDesc(pid);
        list.forEach(a -> {
            doctorRepository.findById(a.getDoctorId()).ifPresent(d -> a.setDoctorName(d.getName()));
            departmentRepository.findById(a.getDeptId()).ifPresent(d -> a.setDeptName(d.getName()));
        });
        return list;
    }

    /** 我的检查/检验报告（仅已出报告）。 */
    public List<ExamRequest> myReports(Long userId) {
        Long pid = resolvePatient(userId).getId();
        return examRequestRepository.findByPatientIdOrderByCreatedAtDesc(pid).stream()
                .filter(e -> e.getStatus() == ExamStatus.REPORTED)
                .collect(Collectors.toList());
    }

    /** 我的处方（含明细与医生名）。 */
    @Transactional(readOnly = true)
    public List<Prescription> myPrescriptions(Long userId) {
        Long pid = resolvePatient(userId).getId();
        List<Prescription> list = prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(pid);
        list.forEach(rx -> {
            doctorRepository.findById(rx.getDoctorId()).ifPresent(d -> rx.setDoctorName(d.getName()));
            rx.getItems().size(); // 触发懒加载
        });
        return list;
    }

    /** 我的已缴费账单。 */
    public List<ChargeItem> myBills(Long userId) {
        Long pid = resolvePatient(userId).getId();
        return chargeItemRepository.findByPatientIdAndStatusOrderByCreatedAtAsc(pid, ChargeStatus.PAID);
    }
}
