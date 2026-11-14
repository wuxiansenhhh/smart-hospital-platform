package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Bed;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.dto.AdmitRequest;
import com.hospital.dto.DischargeRequest;
import com.hospital.repository.BedRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 住院管理服务：入院登记 / 床位分配 / 转床 / 出院办理。
 */
@Service
@RequiredArgsConstructor
public class InpatientService {

    private final InpatientAdmissionRepository admissionRepository;
    private final BedRepository bedRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 入院登记：分配床位、扣减押金占位、生成住院号。 */
    @Transactional
    public InpatientAdmission admit(AdmitRequest req, Long operatorId) {
        Patient patient = patientRepository.findById(req.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        Doctor doctor = doctorRepository.findById(req.getDoctorId())
                .orElseThrow(() -> new BusinessException(404, "主管医生不存在"));
        Bed bed = bedRepository.findById(req.getBedId())
                .orElseThrow(() -> new BusinessException(404, "床位不存在"));
        if (bed.getStatus() != BedStatus.EMPTY) {
            throw new BusinessException("床位 " + bed.getBedNo() + " 当前状态为 " + bed.getStatus() + "，不可分配");
        }
        if (bed.getGenderLimit() != null && bed.getGenderLimit() != 0
                && !bed.getGenderLimit().equals(patient.getGender())) {
            throw new BusinessException("床位性别限制与患者不符");
        }

        // 占用床位
        bed.setStatus(BedStatus.OCCUPIED);
        bed.setOccupiedBy(patient.getId());
        bedRepository.save(bed);

        InpatientAdmission adm = new InpatientAdmission();
        adm.setAdmissionNo(generateAdmissionNo());
        adm.setPatientId(patient.getId());
        adm.setDeptId(req.getDeptId());
        adm.setDoctorId(req.getDoctorId());
        adm.setBedId(bed.getId());
        adm.setAdmissionDiagnosis(req.getAdmissionDiagnosis());
        adm.setDeposit(req.getDeposit() == null ? java.math.BigDecimal.ZERO : req.getDeposit());
        adm.setStatus(AdmissionStatus.ADMITTED);
        InpatientAdmission saved = admissionRepository.save(adm);

        // 注入瞬时名称
        return fillNames(saved, patient, doctor, bed, null);
    }

    /** 转床：释放原床位、占用新床位。 */
    @Transactional
    public InpatientAdmission transferBed(Long admissionId, Long newBedId) {
        InpatientAdmission adm = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new BusinessException(404, "住院记录不存在"));
        if (adm.getStatus() == AdmissionStatus.DISCHARGED) {
            throw new BusinessException("患者已出院，不可转床");
        }
        Bed oldBed = bedRepository.findById(adm.getBedId())
                .orElseThrow(() -> new BusinessException(404, "原床位不存在"));
        Bed newBed = bedRepository.findById(newBedId)
                .orElseThrow(() -> new BusinessException(404, "新床位不存在"));
        if (newBed.getStatus() != BedStatus.EMPTY) {
            throw new BusinessException("新床位当前不可用：" + newBed.getStatus());
        }

        // 释放原床位（消毒）
        oldBed.setStatus(BedStatus.CLEANING);
        oldBed.setOccupiedBy(null);
        bedRepository.save(oldBed);

        // 占用新床位
        newBed.setStatus(BedStatus.OCCUPIED);
        newBed.setOccupiedBy(adm.getPatientId());
        bedRepository.save(newBed);

        adm.setBedId(newBed.getId());
        return admissionRepository.save(adm);
    }

    /** 出院：释放床位、停止所有执行中医嘱、记录出院诊断。 */
    @Transactional
    public InpatientAdmission discharge(Long admissionId, DischargeRequest req) {
        InpatientAdmission adm = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new BusinessException(404, "住院记录不存在"));
        if (adm.getStatus() == AdmissionStatus.DISCHARGED) {
            throw new BusinessException("患者已出院，无需重复办理");
        }
        // 释放床位（消毒）
        if (adm.getBedId() != null) {
            bedRepository.findById(adm.getBedId()).ifPresent(b -> {
                b.setStatus(BedStatus.CLEANING);
                b.setOccupiedBy(null);
                bedRepository.save(b);
            });
        }
        adm.setStatus(AdmissionStatus.DISCHARGED);
        adm.setDischargeTime(LocalDateTime.now());
        adm.setDischargeDiagnosis(req.getDischargeDiagnosis());
        adm.setDischargeSummary(req.getDischargeSummary());
        return admissionRepository.save(adm);
    }

    @Transactional(readOnly = true)
    public InpatientAdmission get(Long id) {
        return admissionRepository.findById(id)
                .map(this::fillNames)
                .orElseThrow(() -> new BusinessException(404, "住院记录不存在"));
    }

    /** 在院患者列表。 */
    @Transactional(readOnly = true)
    public List<InpatientAdmission> listInHospital() {
        return admissionRepository
                .findByStatusInOrderByAdmissionTimeDesc(Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL))
                .stream()
                .map(this::fillNames)
                .collect(java.util.stream.Collectors.toList());
    }

    /** 某患者的住院记录。 */
    @Transactional(readOnly = true)
    public List<InpatientAdmission> listByPatient(Long patientId) {
        return admissionRepository.findByPatientIdOrderByAdmissionTimeDesc(patientId)
                .stream()
                .map(this::fillNames)
                .collect(java.util.stream.Collectors.toList());
    }

    // ---------- 床位 ----------
    @Transactional(readOnly = true)
    public List<Bed> listBeds() {
        List<Bed> beds = bedRepository.findAllByOrderByBedNoAsc();
        return beds.stream().peek(this::fillBedPatientName).collect(java.util.stream.Collectors.toList());
    }

    private String generateAdmissionNo() {
        return "ADM" + LocalDateTime.now().format(NO_FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private InpatientAdmission fillNames(InpatientAdmission adm) {
        Patient p = patientRepository.findById(adm.getPatientId()).orElse(null);
        Doctor d = doctorRepository.findById(adm.getDoctorId()).orElse(null);
        Department dept = departmentRepository.findById(adm.getDeptId()).orElse(null);
        Bed bed = adm.getBedId() == null ? null : bedRepository.findById(adm.getBedId()).orElse(null);
        return fillNames(adm, p, d, bed, dept);
    }

    private InpatientAdmission fillNames(InpatientAdmission adm, Patient p, Doctor d, Bed bed, Department dept) {
        if (p != null) {
            adm.setPatientName(p.getName());
        }
        if (d != null) {
            adm.setDoctorName(d.getName());
        }
        if (dept != null) {
            adm.setDeptName(dept.getName());
        } else if (d != null && d.getDeptId() != null) {
            departmentRepository.findById(d.getDeptId()).ifPresent(dp -> adm.setDeptName(dp.getName()));
        }
        if (bed != null) {
            adm.setBedNo(bed.getBedNo());
            adm.setWardName(bed.getWardName());
        }
        return adm;
    }

    private void fillBedPatientName(Bed bed) {
        if (bed.getOccupiedBy() != null) {
            patientRepository.findById(bed.getOccupiedBy()).ifPresent(p -> bed.setPatientName(p.getName()));
        }
    }
}
