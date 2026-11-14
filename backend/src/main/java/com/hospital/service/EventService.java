package com.hospital.service;

import com.hospital.domain.Appointment;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.HospitalEvent;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.LabResult;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.Prescription;
import com.hospital.domain.Surgery;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.HospitalEventRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.LabResultRepository;
import com.hospital.repository.OperatingRoomRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.SurgeryRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 医院事件中心：从真实业务数据幂等同步事件流，供 IOC/数字孪生/AI 消费。
 */
@Service
@RequiredArgsConstructor
public class EventService {

    private final HospitalEventRepository eventRepository;
    private final AppointmentRepository appointmentRepository;
    private final VisitRepository visitRepository;
    private final ExamRequestRepository examRepository;
    private final LabResultRepository labResultRepository;
    private final InpatientAdmissionRepository inpatientAdmissionRepository;
    private final SurgeryRepository surgeryRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final OperatingRoomRepository operatingRoomRepository;

    /** 同步业务事件并返回全部（时间倒序，最近 100 条）。 */
    @Transactional
    public List<HospitalEvent> list() {
        syncFromBusiness();
        List<HospitalEvent> all = eventRepository.findAllByOrderByTimestampDesc();
        return all.size() > 100 ? all.subList(0, 100) : all;
    }

    /** 某患者的事件时间线。 */
    @Transactional
    public List<HospitalEvent> byPatient(Long patientId) {
        syncFromBusiness();
        return eventRepository.findByPatientIdOrderByTimestampDesc(patientId);
    }

    private void syncFromBusiness() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        // 挂号
        for (Appointment a : appointmentRepository.findByVisitDate(today)) {
            upsert("EVT-REG-" + a.getId(), "PATIENT_REGISTERED", "patient", String.valueOf(a.getPatientId()),
                    a.getPatientId(), a.getDeptId(), "b-outpatient", 1, "门诊大厅", "info", "HIS",
                    a.getCreatedAt(), "患者挂号", null);
        }
        // 接诊
        for (Visit v : visitRepository.findAll()) {
            if (v.getStartedAt() == null || v.getStartedAt().isBefore(dayStart) || !v.getStartedAt().isBefore(dayEnd)) continue;
            upsert("EVT-VISIT-" + v.getId(), "VISIT_STARTED", "visit", String.valueOf(v.getId()),
                    v.getPatientId(), v.getDeptId(), "b-outpatient", 2, "诊室", "info", "HIS",
                    v.getStartedAt(), "患者接诊", v.getVisitNo());
        }
        // 检查
        for (ExamRequest er : examRepository.findByCreatedAtBetween(dayStart, dayEnd)) {
            String type = er.getStatus() == ExamStatus.REPORTED ? "EXAM_COMPLETED"
                    : er.getStatus() == ExamStatus.IN_PROGRESS ? "EXAM_STARTED" : "EXAM_ORDERED";
            String label = er.getStatus() == ExamStatus.REPORTED ? "检查报告出具"
                    : er.getStatus() == ExamStatus.IN_PROGRESS ? "检查执行中" : "开立检查";
            upsert("EVT-EXAM-" + er.getId(), type, "exam", String.valueOf(er.getId()),
                    er.getPatientId(), null, "b-medicaltech", 1, "医技楼", "info", "PACS",
                    er.getCreatedAt(), label, er.getItemName());
        }
        // 危急值
        for (LabResult lr : labResultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse()) {
            upsert("EVT-CRIT-" + lr.getId(), "CRITICAL_VALUE", "lab", String.valueOf(lr.getId()),
                    null, null, "b-medicaltech", 2, "检验科", "critical", "LIS",
                    lr.getResultTime(), "检验危急值：" + lr.getTestItem() + " " + lr.getResultValue(), null);
        }
        // 住院
        List<AdmissionStatus> statuses = Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL, AdmissionStatus.DISCHARGED);
        for (InpatientAdmission ia : inpatientAdmissionRepository.findByStatusInOrderByAdmissionTimeDesc(statuses)) {
            if (ia.getStatus() == AdmissionStatus.DISCHARGED) {
                upsert("EVT-DIS-" + ia.getId(), "PATIENT_DISCHARGED", "admission", String.valueOf(ia.getId()),
                        ia.getPatientId(), ia.getDeptId(), "b-inpatient", 2, "住院楼", "info", "HIS",
                        ia.getDischargeTime(), "患者出院", ia.getAdmissionDiagnosis());
            } else {
                upsert("EVT-ADM-" + ia.getId(), "PATIENT_ADMITTED", "admission", String.valueOf(ia.getId()),
                        ia.getPatientId(), ia.getDeptId(), "b-inpatient", 2, "住院楼", "info", "HIS",
                        ia.getAdmissionTime(), "收治入院", ia.getAdmissionDiagnosis());
            }
        }
        // 手术
        for (Surgery s : surgeryRepository.findAllByOrderByIdDesc()) {
            if (s.getStatus() == SurgeryStatus.IN_PROGRESS) {
                upsert("EVT-SURG-" + s.getId(), "SURGERY_STARTED", "surgery", String.valueOf(s.getId()),
                        s.getPatientId(), s.getDeptId(), "b-inpatient", 4, "手术中心", "warning", "HIS",
                        s.getActualStart(), "手术进行中", s.getProcedureName());
            } else if (s.getStatus() == SurgeryStatus.COMPLETED) {
                upsert("EVT-SURGC-" + s.getId(), "SURGERY_COMPLETED", "surgery", String.valueOf(s.getId()),
                        s.getPatientId(), s.getDeptId(), "b-inpatient", 4, "手术中心", "info", "HIS",
                        s.getActualEnd(), "手术完成", s.getProcedureName());
            }
        }
        // 设备故障（手术室维护）
        for (OperatingRoom or : operatingRoomRepository.findAllByOrderByRoomNoAsc()) {
            if (or.getStatus() == RoomStatus.MAINTENANCE) {
                upsert("EVT-EQ-" + or.getRoomNo(), "EQUIPMENT_FAULT", "equipment", or.getRoomNo(),
                        null, or.getDeptId(), "b-inpatient", 4, "手术中心", "warning", "HIS",
                        null, or.getRoomName() + " 维护中", null);
            }
        }
        // 处方（今日）
        for (Prescription p : prescriptionRepository.findByCreatedAtBetween(dayStart, dayEnd)) {
            upsert("EVT-RX-" + p.getId(), "PRESCRIPTION_CREATED", "prescription", String.valueOf(p.getId()),
                    p.getPatientId(), null, "b-outpatient", 1, "药房", "info", "HIS",
                    p.getCreatedAt(), "开具处方", p.getDiagnosis());
        }
    }

    private void upsert(String eventNo, String eventType, String entityType, String entityId,
                        Long patientId, Long deptId, String buildingId, Integer floor, String location,
                        String severity, String source, LocalDateTime ts, String summary, String payload) {
        if (eventRepository.findByEventNo(eventNo).isPresent()) {
            return;
        }
        HospitalEvent e = new HospitalEvent();
        e.setEventNo(eventNo);
        e.setEventType(eventType);
        e.setEntityType(entityType);
        e.setEntityId(entityId);
        e.setPatientId(patientId);
        e.setDepartmentId(deptId);
        e.setBuildingId(buildingId);
        e.setFloor(floor);
        e.setLocation(location);
        e.setSeverity(severity);
        e.setSource(source);
        e.setTimestamp(ts == null ? LocalDateTime.now() : ts);
        e.setSummary(summary);
        e.setPayload(payload);
        eventRepository.save(e);
    }
}
