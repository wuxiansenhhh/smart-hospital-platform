package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.AnesthesiaRecord;
import com.hospital.domain.Patient;
import com.hospital.domain.Surgery;
import com.hospital.dto.AnesthesiaRecordRequest;
import com.hospital.repository.AnesthesiaRecordRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.SurgeryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 麻醉记录服务：保存/更新麻醉记录、开始/结束麻醉、按手术或患者查询。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnesthesiaService {

    private final AnesthesiaRecordRepository recordRepository;
    private final SurgeryRepository surgeryRepository;
    private final PatientRepository patientRepository;

    /** 保存/更新麻醉记录（按 surgeryId upsert）。 */
    @Transactional
    public AnesthesiaRecord save(AnesthesiaRecordRequest req) {
        Surgery surgery = surgeryRepository.findById(req.getSurgeryId())
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        AnesthesiaRecord rec = recordRepository.findBySurgeryId(surgery.getId())
                .orElseGet(AnesthesiaRecord::new);
        rec.setSurgeryId(surgery.getId());
        rec.setPatientId(surgery.getPatientId());
        rec.setAnesthesiologistId(req.getAnesthesiologistId() != null
                ? req.getAnesthesiologistId() : surgery.getAnesthesiologistId());
        rec.setAnesthesiologistName(req.getAnesthesiologistName() != null
                ? req.getAnesthesiologistName() : surgery.getAnesthesiologistName());
        if (req.getInduction() != null) rec.setInduction(req.getInduction());
        if (req.getMaintenance() != null) rec.setMaintenance(req.getMaintenance());
        if (req.getMedication() != null) rec.setMedication(req.getMedication());
        if (req.getEvents() != null) rec.setEvents(req.getEvents());
        if (req.getVitalSigns() != null) rec.setVitalSigns(req.getVitalSigns());
        if (req.getInfusionVolume() != null) rec.setInfusionVolume(req.getInfusionVolume());
        if (req.getComplication() != null) rec.setComplication(req.getComplication());
        if (req.getPostOpAssessment() != null) rec.setPostOpAssessment(req.getPostOpAssessment());
        return fillNames(recordRepository.save(rec));
    }

    /** 开始麻醉（记录开始时间）。 */
    @Transactional
    public AnesthesiaRecord start(Long surgeryId) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        AnesthesiaRecord rec = recordRepository.findBySurgeryId(surgeryId).orElseGet(() -> {
            AnesthesiaRecord r = new AnesthesiaRecord();
            r.setSurgeryId(surgeryId);
            r.setPatientId(surgery.getPatientId());
            r.setAnesthesiologistId(surgery.getAnesthesiologistId());
            r.setAnesthesiologistName(surgery.getAnesthesiologistName());
            return r;
        });
        rec.setAnesthesiaStart(LocalDateTime.now());
        return fillNames(recordRepository.save(rec));
    }

    /** 结束麻醉（记录结束时间）。 */
    @Transactional
    public AnesthesiaRecord finish(Long surgeryId) {
        AnesthesiaRecord rec = recordRepository.findBySurgeryId(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "麻醉记录不存在"));
        rec.setAnesthesiaEnd(LocalDateTime.now());
        return fillNames(recordRepository.save(rec));
    }

    @Transactional(readOnly = true)
    public AnesthesiaRecord getBySurgery(Long surgeryId) {
        return recordRepository.findBySurgeryId(surgeryId).map(this::fillNames).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<AnesthesiaRecord> listByPatient(Long patientId) {
        return recordRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .map(this::fillNames).collect(Collectors.toList());
    }

    private AnesthesiaRecord fillNames(AnesthesiaRecord r) {
        if (r.getPatientId() != null) {
            patientRepository.findById(r.getPatientId()).ifPresent(p -> r.setPatientName(p.getName()));
        }
        if (r.getSurgeryId() != null) {
            surgeryRepository.findById(r.getSurgeryId()).ifPresent(s -> r.setProcedureName(s.getProcedureName()));
        }
        return r;
    }
}
