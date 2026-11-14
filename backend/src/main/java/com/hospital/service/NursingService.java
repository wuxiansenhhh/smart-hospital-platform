package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.NursingRecord;
import com.hospital.domain.User;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.dto.NursingRecordRequest;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.NursingRecordRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 住院护理服务：录入生命体征与护理措施、查询记录。
 */
@Service
@RequiredArgsConstructor
public class NursingService {

    private final NursingRecordRepository nursingRepository;
    private final InpatientAdmissionRepository admissionRepository;
    private final UserRepository userRepository;

    @Transactional
    public NursingRecord create(NursingRecordRequest req, Long nurseId) {
        InpatientAdmission adm = admissionRepository.findById(req.getAdmissionId())
                .orElseThrow(() -> new BusinessException(404, "住院记录不存在"));
        if (adm.getStatus() == AdmissionStatus.DISCHARGED) {
            throw new BusinessException("患者已出院，不可录入护理记录");
        }
        User nurse = userRepository.findById(nurseId)
                .orElseThrow(() -> new BusinessException(404, "护士账号不存在"));

        NursingRecord rec = new NursingRecord();
        rec.setAdmissionId(req.getAdmissionId());
        rec.setPatientId(req.getPatientId());
        rec.setNurseId(nurseId);
        rec.setTemperature(req.getTemperature());
        rec.setPulse(req.getPulse());
        rec.setRespiration(req.getRespiration());
        rec.setSystolic(req.getSystolic());
        rec.setDiastolic(req.getDiastolic());
        rec.setSpo2(req.getSpo2());
        rec.setPainScore(req.getPainScore());
        rec.setConsciousness(req.getConsciousness());
        rec.setNursingMeasures(req.getNursingMeasures());
        rec.setNotes(req.getNotes());

        NursingRecord saved = nursingRepository.save(rec);
        saved.setPatientName(adm.getPatientName());
        saved.setNurseName(nurse.getName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<NursingRecord> listByAdmission(Long admissionId) {
        return nursingRepository.findByAdmissionIdOrderByRecordTimeDesc(admissionId)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<NursingRecord> listByPatient(Long patientId) {
        return nursingRepository.findByPatientIdOrderByRecordTimeDesc(patientId)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    private NursingRecord fillNames(NursingRecord rec) {
        if (rec.getPatientName() == null) {
            admissionRepository.findById(rec.getAdmissionId()).ifPresent(adm -> {
                if (adm.getPatientName() != null) {
                    rec.setPatientName(adm.getPatientName());
                } else {
                    rec.setPatientName(String.valueOf(adm.getPatientId()));
                }
            });
        }
        if (rec.getNurseName() == null && rec.getNurseId() != null) {
            userRepository.findById(rec.getNurseId()).ifPresent(u -> rec.setNurseName(u.getName()));
        }
        return rec;
    }
}
