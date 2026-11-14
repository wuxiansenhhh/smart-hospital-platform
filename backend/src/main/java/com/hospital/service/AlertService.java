package com.hospital.service;

import com.hospital.domain.Bed;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.HospitalAlert;
import com.hospital.domain.LabResult;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.enums.AlertLevel;
import com.hospital.domain.enums.AlertStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.repository.BedRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.HospitalAlertRepository;
import com.hospital.repository.LabResultRepository;
import com.hospital.repository.OperatingRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 医院统一告警中心：从真实业务数据幂等生成告警，并支持告警闭环（待处理→处理中→已处理→已关闭）。
 */
@Service
@RequiredArgsConstructor
public class AlertService {

    private final HospitalAlertRepository alertRepository;
    private final LabResultRepository labResultRepository;
    private final BedRepository bedRepository;
    private final ExamRequestRepository examRepository;
    private final OperatingRoomRepository operatingRoomRepository;

    /** 从业务数据幂等同步告警，然后返回全部告警（按时间倒序）。 */
    @Transactional
    public List<HospitalAlert> list() {
        syncFromBusiness();
        return alertRepository.findAllByOrderByCreatedAtDesc();
    }

    /** 待处理告警数（驾驶舱用）。 */
    @Transactional
    public long countPending() {
        syncFromBusiness();
        return alertRepository.findByStatusOrderByCreatedAtDesc(AlertStatus.PENDING).size();
    }

    /** 确认告警（待处理 → 处理中）。 */
    @Transactional
    public HospitalAlert acknowledge(Long id, String handler) {
        HospitalAlert a = alertRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        if (a.getStatus() == AlertStatus.PENDING) {
            a.setStatus(AlertStatus.PROCESSING);
            a.setHandler(handler);
            a.setHandledAt(LocalDateTime.now());
        }
        return a;
    }

    /** 处理完成（处理中 → 已处理）。 */
    @Transactional
    public HospitalAlert resolve(Long id, String note) {
        HospitalAlert a = alertRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        if (a.getStatus() == AlertStatus.PROCESSING) {
            a.setStatus(AlertStatus.RESOLVED);
            a.setHandleNote(note);
            a.setResolvedAt(LocalDateTime.now());
        }
        return a;
    }

    /** 关闭告警（已处理 → 已关闭）。 */
    @Transactional
    public HospitalAlert close(Long id) {
        HospitalAlert a = alertRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        if (a.getStatus() == AlertStatus.RESOLVED || a.getStatus() == AlertStatus.PROCESSING) {
            a.setStatus(AlertStatus.CLOSED);
        }
        return a;
    }

    // ============================================================
    // 从业务数据推导告警（幂等：alertNo 唯一）
    // ============================================================

    private void syncFromBusiness() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        // 1) 检验危急值（临床）
        for (LabResult lr : labResultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse()) {
            upsert("CRIT-" + lr.getId(), "clinical", AlertLevel.CRITICAL,
                    "检验危急值：" + lr.getTestItem() + " " + lr.getResultValue(),
                    "b-medicaltech", 2, "检验科", "f1-r42", "lab-" + lr.getId());
        }

        // 2) 床位占用率 > 90%（床位）
        List<Bed> allBeds = bedRepository.findAll();
        long occupied = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        if (!allBeds.isEmpty() && occupied * 100 / allBeds.size() > 90) {
            upsert("BED-OCCUPANCY", "bed", AlertLevel.MAJOR,
                    "全院床位占用率 " + (occupied * 100 / allBeds.size()) + "%",
                    "b-inpatient", 2, "住院楼", "f1-r25", "bed");
        }

        // 3) 检查室排队 > 10（设备）
        List<ExamRequest> todayExams = examRepository.findByCreatedAtBetween(dayStart, dayEnd);
        Map<String, Long> queueByType = todayExams.stream()
                .filter(e -> e.getStatus() == ExamStatus.ORDERED || e.getStatus() == ExamStatus.RECEIVED)
                .collect(Collectors.groupingBy(e -> typeKey(e), Collectors.counting()));
        queueByType.forEach((type, count) -> {
            if (count > 10) {
                upsert("QUEUE-" + type, "equipment", AlertLevel.MINOR,
                        type + " 检查排队 " + count + " 人",
                        "b-medicaltech", 1, "影像科", "f1-r36", type);
            }
        });

        // 4) 手术室维护/故障（设备）
        for (OperatingRoom or : operatingRoomRepository.findAllByOrderByRoomNoAsc()) {
            if (or.getStatus() == RoomStatus.MAINTENANCE) {
                upsert("OR-MAINT-" + or.getRoomNo(), "equipment", AlertLevel.MAJOR,
                        or.getRoomName() + " 维护中",
                        "b-inpatient", 4, "手术中心", "f1-r25", or.getRoomNo());
            }
        }
    }

    private String typeKey(ExamRequest e) {
        if (e.getExamType() == ExamType.LIS) return "检验";
        if (e.getExamType() == ExamType.ECG) return "ECG";
        if (e.getModality() != null) return e.getModality();
        return e.getItemName();
    }

    private void upsert(String alertNo, String type, AlertLevel level, String message,
                        String buildingId, Integer floor, String location, String targetRoomId, String targetEntityId) {
        if (alertRepository.findByAlertNo(alertNo).isPresent()) {
            return;
        }
        HospitalAlert a = new HospitalAlert();
        a.setAlertNo(alertNo);
        a.setType(type);
        a.setLevel(level);
        a.setMessage(message);
        a.setBuildingId(buildingId);
        a.setFloor(floor);
        a.setLocation(location);
        a.setTargetRoomId(targetRoomId);
        a.setTargetEntityId(targetEntityId);
        a.setStatus(AlertStatus.PENDING);
        alertRepository.save(a);
    }
}
