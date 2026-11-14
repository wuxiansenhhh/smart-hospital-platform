package com.hospital.service;

import com.hospital.domain.Bed;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.repository.BedRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.OperatingRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 医院级统一运营聚合（Hospital IOC 数据源）：
 * 健康度画像（管理指标，非医疗诊断）+ 资源压力指数 + 核心运营指标。
 */
@Service
@RequiredArgsConstructor
public class HospitalOverviewService {

    private final BedRepository bedRepository;
    private final EmergencyVisitRepository emergencyVisitRepository;
    private final ExamRequestRepository examRepository;
    private final OperatingRoomRepository operatingRoomRepository;
    private final InpatientAdmissionRepository inpatientAdmissionRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        Map<String, Object> result = new LinkedHashMap<>();

        // ===== 核心运营指标 =====
        List<Bed> allBeds = bedRepository.findAll();
        long totalBeds = allBeds.size();
        long occupiedBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        double bedOccupancy = totalBeds == 0 ? 0 : Math.round(occupiedBeds * 1000.0 / totalBeds) / 10.0;

        List<EmergencyVisit> emergencies = emergencyVisitRepository.findAllByOrderByVisitTimeDesc();
        long rescuing = emergencies.stream()
                .filter(v -> v.getStatus() == EmergencyVisitStatus.RESCUING || v.getStatus() == EmergencyVisitStatus.IN_TREATMENT)
                .count();
        long emergencyTotal = emergencies.stream()
                .filter(v -> v.getVisitTime() != null && !v.getVisitTime().isBefore(dayStart) && v.getVisitTime().isBefore(dayEnd))
                .count();

        long inHospital = inpatientAdmissionRepository.findByStatusInOrderByAdmissionTimeDesc(
                Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL)).size();

        long examsQueued = examRepository.findByCreatedAtBetween(dayStart, dayEnd).stream()
                .filter(e -> e.getStatus() == ExamStatus.ORDERED || e.getStatus() == ExamStatus.RECEIVED)
                .count();
        long equipmentFault = operatingRoomRepository.findAllByOrderByRoomNoAsc().stream()
                .filter(o -> o.getStatus() == RoomStatus.MAINTENANCE)
                .count();

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalBeds", totalBeds);
        metrics.put("occupiedBeds", occupiedBeds);
        metrics.put("bedOccupancy", bedOccupancy);
        metrics.put("emergencyTotal", emergencyTotal);
        metrics.put("rescuing", rescuing);
        metrics.put("inHospital", inHospital);
        metrics.put("examsQueued", examsQueued);
        metrics.put("equipmentFault", equipmentFault);
        result.put("metrics", metrics);

        // ===== 健康度画像（0-100，管理指标） =====
        Map<String, Object> portrait = new LinkedHashMap<>();
        // 医疗运营健康度：基础分扣减危急值/抢救压力
        int healthcare = clamp(100 - (int) rescuing * 4 - (int) Math.max(0, emergencyTotal - 5) * 2, 0, 100);
        // 资源健康度：床位使用率 50%-90% 为健康区间；过低=资源充裕（轻微降分），过高=紧张
        int resource;
        if (bedOccupancy < 40) {
            resource = 85;
        } else if (bedOccupancy <= 90) {
            resource = 100;
        } else if (bedOccupancy <= 95) {
            resource = 80;
        } else {
            resource = clamp(100 - (int) Math.round((bedOccupancy - 95) * 6), 0, 100);
        }
        // 设施健康度：设备故障扣分
        int facility = clamp(100 - (int) equipmentFault * 15, 0, 100);
        // 急诊压力：越高越紧张（这里表示压力，非健康度）
        int emergencyPressure = clamp((int) rescuing * 15 + (int) Math.max(0, emergencyTotal - 3) * 5, 0, 100);
        // 检查负荷：排队越多压力越大
        int examPressure = clamp((int) examsQueued * 8, 0, 100);

        portrait.put("healthcareOperations", healthcare);
        portrait.put("resourceHealth", resource);
        portrait.put("facilityHealth", facility);
        portrait.put("emergencyPressure", emergencyPressure);
        portrait.put("examPressure", examPressure);
        result.put("portrait", portrait);

        // ===== 资源压力指数（0-100，越高越紧张） =====
        List<Map<String, Object>> pressure = new ArrayList<>();
        pressure.add(pressureItem("床位", bedOccupancy, "b-inpatient", 2, "住院楼"));
        pressure.add(pressureItem("急诊", emergencyPressure, "b-emergency", 1, "急诊楼"));
        pressure.add(pressureItem("检查队列", examPressure, "b-medicaltech", 1, "医技楼"));

        result.put("resourcePressure", pressure);

        return result;
    }

    private Map<String, Object> pressureItem(String name, double value, String buildingId, int floor, String location) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("value", value);
        m.put("level", value >= 80 ? "严重" : value >= 60 ? "紧张" : value >= 40 ? "注意" : "正常");
        m.put("buildingId", buildingId);
        m.put("floor", floor);
        m.put("location", location);
        return m;
    }

    private int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
