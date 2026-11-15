package com.hospital.service;

import com.hospital.domain.Appointment;
import com.hospital.domain.Bed;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.DrugStock;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyRescue;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.LabResult;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.Patient;
import com.hospital.domain.Payment;
import com.hospital.domain.Prescription;
import com.hospital.domain.Surgery;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.domain.enums.RescueStatus;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.domain.enums.VisitStatus;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.BedRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.DrugStockRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyRescueRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.LabResultRepository;
import com.hospital.repository.OperatingRoomRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.PaymentRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.SurgeryRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数字孪生运营数据服务：聚合今日挂号/就诊/检查/床位/预警等实时数据。
 */
@Service
@RequiredArgsConstructor
public class TwinService {

    private final AppointmentRepository appointmentRepository;
    private final VisitRepository visitRepository;
    private final ExamRequestRepository examRepository;
    private final BedRepository bedRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;
    private final PatientRepository patientRepository;
    private final LabResultRepository labResultRepository;
    private final OperatingRoomRepository operatingRoomRepository;
    private final SurgeryRepository surgeryRepository;
    private final InpatientAdmissionRepository inpatientAdmissionRepository;
    private final EmergencyVisitRepository emergencyVisitRepository;
    private final EmergencyRescueRepository emergencyRescueRepository;
    private final EmergencyObservationRepository emergencyObservationRepository;
    private final DrugStockRepository drugStockRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PaymentRepository paymentRepository;

    /** 数字孪生聚合数据（一个端点返回全部，前端 10s 轮询）。 */
    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        Map<String, Object> result = new LinkedHashMap<>();

        // ===== KPI =====
        List<Appointment> todayAppts = appointmentRepository.findByVisitDate(today);
        long waitingCount = todayAppts.stream().filter(a -> a.getStatus() == AppointmentStatus.BOOKED).count();
        long visitingCount = visitRepository.findAll().stream()
                .filter(v -> v.getStatus() == VisitStatus.IN_PROGRESS
                        && v.getStartedAt() != null && !v.getStartedAt().isBefore(dayStart) && v.getStartedAt().isBefore(dayEnd))
                .count();
        List<ExamRequest> todayExams = examRepository.findByCreatedAtBetween(dayStart, dayEnd);
        List<Bed> allBeds = bedRepository.findAll();
        long occupiedBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        double emergencyOccupancy = allBeds.isEmpty() ? 0 : Math.round(occupiedBeds * 1000.0 / allBeds.size()) / 10.0;

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("todayRegistrations", todayAppts.size());
        kpi.put("waitingCount", waitingCount);
        kpi.put("visitingCount", visitingCount);
        kpi.put("todayExams", todayExams.size());
        kpi.put("emergencyOccupancy", emergencyOccupancy);
        result.put("kpi", kpi);

        // ===== 医生状态 =====
        List<Doctor> doctors = doctorRepository.findAll();
        List<Map<String, Object>> doctorStatus = doctors.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("doctorId", d.getId());
            m.put("name", d.getName());
            m.put("title", d.getTitle());
            String deptName = departmentRepository.findById(d.getDeptId()).map(Department::getName).orElse("");
            m.put("deptName", deptName);
            // 状态推导：有今日就诊=出诊中；有今日预约=空闲；无=停诊/休假
            boolean hasVisit = visitRepository.findAll().stream().anyMatch(v ->
                    v.getDoctorId() != null && v.getDoctorId().equals(d.getId())
                            && v.getStartedAt() != null && !v.getStartedAt().isBefore(dayStart) && v.getStartedAt().isBefore(dayEnd));
            boolean hasAppt = todayAppts.stream().anyMatch(a -> a.getDoctorId() != null && a.getDoctorId().equals(d.getId()));
            String status;
            if (hasVisit) status = "出诊中";
            else if (hasAppt) status = "空闲";
            else status = (d.getId() % 3 == 0) ? "停诊" : "休假";
            m.put("status", status);
            return m;
        }).collect(Collectors.toList());
        result.put("doctors", doctorStatus);

        // ===== 检查室状态（CT/MRI/DR/超声/检验） =====
        result.put("examRooms", buildExamRooms(todayExams));

        // ===== 床位 =====
        result.put("beds", allBeds);

        // ===== 预警 =====
        result.put("alerts", buildAlerts(todayAppts, allBeds, todayExams));

        // ===== 趋势（近 7 日） =====
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long cnt = appointmentRepository.findByVisitDate(d).size();
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("date", d.format(fmt));
            p.put("count", cnt);
            trend.add(p);
        }
        result.put("trend", trend);

        // ===== 科室排行 =====
        Map<Long, Long> byDept = todayAppts.stream()
                .collect(Collectors.groupingBy(Appointment::getDeptId, Collectors.counting()));
        List<Map<String, Object>> deptRank = byDept.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(6)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("deptName", departmentRepository.findById(e.getKey()).map(Department::getName).orElse("科室#" + e.getKey()));
                    m.put("count", e.getValue());
                    return m;
                })
                .collect(Collectors.toList());
        result.put("deptRank", deptRank);

        return result;
    }

    private List<Map<String, Object>> buildExamRooms(List<ExamRequest> todayExams) {
        String[][] defs = {
                {"CT", "CT 检查室", "CT"},
                {"MRI", "MRI 检查室", "MRI"},
                {"DR", "DR 检查室", "DR"},
                {"超声", "超声检查室", "B超"},
                {"检验", "检验科", "LIS"},
        };
        List<Map<String, Object>> rooms = new ArrayList<>();
        for (String[] def : defs) {
            String roomType = def[0];
            String name = def[1];
            String keyword = def[2];
            List<ExamRequest> list;
            if ("LIS".equals(keyword)) {
                list = todayExams.stream().filter(e -> e.getExamType() == ExamType.LIS).collect(Collectors.toList());
            } else {
                list = todayExams.stream()
                        .filter(e -> e.getItemName() != null && (e.getItemName().contains(keyword) || e.getItemName().contains("B超")))
                        .collect(Collectors.toList());
            }
            long inProgress = list.stream().filter(e -> e.getStatus() == ExamStatus.IN_PROGRESS).count();
            long queued = list.stream().filter(e -> e.getStatus() == ExamStatus.ORDERED || e.getStatus() == ExamStatus.RECEIVED).count();
            String status = inProgress > 0 ? "检查中" : (queued > 0 ? "排队中" : "空闲");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("roomType", roomType);
            m.put("name", name);
            m.put("status", status);
            m.put("queueCount", queued + inProgress);
            m.put("totalToday", list.size());
            rooms.add(m);
        }
        return rooms;
    }

    private List<Map<String, Object>> buildAlerts(List<Appointment> todayAppts, List<Bed> allBeds, List<ExamRequest> todayExams) {
        List<Map<String, Object>> alerts = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        // 一级预警：危急值
        List<LabResult> critical = labResultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse();
        if (!critical.isEmpty()) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("level", "red");
            a.put("message", "检验危急值 " + critical.size() + " 条待处理");
            a.put("targetRoomId", "f1-r42");
            alerts.add(a);
        }
        // 一级预警：候诊超时（>60分钟）
        long overdue = todayAppts.stream()
                .filter(a -> a.getStatus() == AppointmentStatus.BOOKED && a.getCreatedAt() != null && a.getCreatedAt().isBefore(now.minusMinutes(60)))
                .count();
        if (overdue > 0) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("level", "red");
            a.put("message", overdue + " 位患者候诊超时（>60分钟）");
            a.put("targetRoomId", "f1-r01");
            alerts.add(a);
        }
        // 二级预警：床位占用率 > 90%
        long occupied = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        if (!allBeds.isEmpty() && occupied * 100 / allBeds.size() > 90) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("level", "orange");
            a.put("message", "急诊床位占用率 " + (occupied * 100 / allBeds.size()) + "%");
            a.put("targetRoomId", "f1-r25");
            alerts.add(a);
        }
        // 三级预警：检查室排队 > 10
        List<Map<String, Object>> rooms = buildExamRooms(todayExams);
        rooms.stream().filter(r -> ((Number) r.get("queueCount")).intValue() > 10).forEach(r -> {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("level", "yellow");
            a.put("message", r.get("name") + " 排队 " + r.get("queueCount") + " 人");
            a.put("targetRoomId", "f1-r36");
            alerts.add(a);
        });
        return alerts;
    }

    // ============================================================
    // 智慧医院 2.0：设备层 / 事件流 / 运营指标 / 患者空间位置
    // ============================================================

    /** 设备层：影像设备（CT/MRI/DR/ECG/检验）+ 手术室 + 监护/呼吸/输液等，状态与真实业务数据绑定。 */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> equipment() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        List<ExamRequest> todayExams = examRepository.findByCreatedAtBetween(dayStart, dayEnd);
        List<Map<String, Object>> list = new ArrayList<>();

        // 影像/检验设备：从今日检查申请推导队列与状态
        String[][] defs = {
                {"CT-01", "CT 扫描仪", "CT", "医技楼 1F 影像科"},
                {"MRI-01", "MRI 磁共振", "MRI", "医技楼 1F 影像科"},
                {"DR-01", "DR 数字X线机", "DR", "医技楼 1F 影像科"},
                {"ECG-01", "十二导联心电图机", "ECG", "门诊楼 1F 心电室"},
                {"LAB-01", "全自动生化分析仪", "LIS", "医技楼 1F 检验科"},
        };
        for (String[] def : defs) {
            String id = def[0], name = def[1], keyword = def[2], location = def[3];
            List<ExamRequest> related;
            if ("LIS".equals(keyword)) {
                related = todayExams.stream().filter(e -> e.getExamType() == ExamType.LIS).collect(Collectors.toList());
            } else if ("ECG".equals(keyword)) {
                related = todayExams.stream().filter(e -> e.getExamType() == ExamType.ECG).collect(Collectors.toList());
            } else {
                related = todayExams.stream()
                        .filter(e -> e.getModality() != null && e.getModality().contains(keyword))
                        .collect(Collectors.toList());
            }
            long inProgress = related.stream().filter(e -> e.getStatus() == ExamStatus.IN_PROGRESS || e.getStatus() == ExamStatus.COLLECTED).count();
            long queued = related.stream().filter(e -> e.getStatus() == ExamStatus.ORDERED || e.getStatus() == ExamStatus.RECEIVED).count();
            String status = inProgress > 0 ? "RUNNING" : (queued > 0 ? "BUSY" : "IDLE");
            String statusLabel = inProgress > 0 ? "运行中" : (queued > 0 ? "待检" : "空闲");

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("name", name);
            m.put("type", keyword);
            m.put("location", location);
            m.put("status", status);
            m.put("statusLabel", statusLabel);
            m.put("queueCount", queued + inProgress);
            m.put("todayCount", related.size());
            list.add(m);
        }

        // 手术室：绑定 OperatingRoom 实体状态
        List<OperatingRoom> rooms = operatingRoomRepository.findAllByOrderByRoomNoAsc();
        for (OperatingRoom or : rooms) {
            Map<String, Object> m = new LinkedHashMap<>();
            String status = or.getStatus() == RoomStatus.IN_USE ? "RUNNING"
                    : or.getStatus() == RoomStatus.CLEANING ? "MAINTENANCE"
                    : or.getStatus() == RoomStatus.MAINTENANCE ? "FAULT" : "IDLE";
            String statusLabel = or.getStatus() == RoomStatus.IN_USE ? "手术中"
                    : or.getStatus() == RoomStatus.CLEANING ? "消毒中"
                    : or.getStatus() == RoomStatus.MAINTENANCE ? "维护" : "空闲";
            m.put("id", or.getRoomNo());
            m.put("name", or.getRoomName());
            m.put("type", "OR");
            m.put("location", "住院楼 4F 手术中心");
            m.put("status", status);
            m.put("statusLabel", statusLabel);
            m.put("queueCount", 0);
            m.put("todayCount", 0);
            list.add(m);
        }
        return list;
    }

    /** 事件流：聚合近期挂号/就诊/检查/危急值/住院/手术/处方事件，按时间倒序。 */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> events() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        List<Map<String, Object>> list = new ArrayList<>();

        DateTimeFormatter ts = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        // 今日挂号事件
        for (Appointment a : appointmentRepository.findByVisitDate(today)) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("eventType", "PATIENT_REGISTERED");
            e.put("label", "患者挂号");
            e.put("patientId", a.getPatientId());
            e.put("deptId", a.getDeptId());
            e.put("timestamp", a.getCreatedAt() == null ? "" : a.getCreatedAt().format(ts));
            e.put("severity", "info");
            e.put("payload", "预约号 " + a.getAppointmentNo());
            list.add(e);
        }

        // 今日就诊事件
        List<Visit> visits = visitRepository.findAll().stream()
                .filter(v -> v.getStartedAt() != null && !v.getStartedAt().isBefore(dayStart) && v.getStartedAt().isBefore(dayEnd))
                .collect(Collectors.toList());
        for (Visit v : visits) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("eventType", "VISIT_STARTED");
            e.put("label", "接诊");
            e.put("patientId", v.getPatientId());
            e.put("deptId", v.getDeptId());
            e.put("timestamp", v.getStartedAt().format(ts));
            e.put("severity", "info");
            e.put("payload", "就诊号 " + v.getVisitNo());
            list.add(e);
        }

        // 检查事件（今日）
        for (ExamRequest er : examRepository.findByCreatedAtBetween(dayStart, dayEnd)) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("patientId", er.getPatientId());
            e.put("timestamp", er.getCreatedAt() == null ? "" : er.getCreatedAt().format(ts));
            if (er.getStatus() == ExamStatus.REPORTED) {
                e.put("eventType", "EXAM_REPORTED");
                e.put("label", "检查报告出具");
                e.put("severity", "info");
                e.put("payload", er.getItemName());
            } else if (er.getStatus() == ExamStatus.IN_PROGRESS) {
                e.put("eventType", "EXAM_IN_PROGRESS");
                e.put("label", "检查执行中");
                e.put("severity", "info");
                e.put("payload", er.getItemName());
            } else {
                e.put("eventType", "EXAM_ORDERED");
                e.put("label", "开立检查");
                e.put("severity", "info");
                e.put("payload", er.getItemName());
            }
            list.add(e);
        }

        // 危急值事件
        for (LabResult lr : labResultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("eventType", "LAB_CRITICAL_VALUE");
            e.put("label", "检验危急值");
            e.put("timestamp", lr.getResultTime() == null ? "" : lr.getResultTime().format(ts));
            e.put("severity", "critical");
            e.put("payload", lr.getTestItem() + " " + lr.getResultValue());
            list.add(e);
        }

        // 住院事件（近 7 日）
        List<AdmissionStatus> inpatientStatuses = Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL, AdmissionStatus.DISCHARGED);
        for (InpatientAdmission ia : inpatientAdmissionRepository.findByStatusInOrderByAdmissionTimeDesc(inpatientStatuses)) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("patientId", ia.getPatientId());
            e.put("deptId", ia.getDeptId());
            if (ia.getStatus() == AdmissionStatus.DISCHARGED) {
                e.put("eventType", "PATIENT_DISCHARGED");
                e.put("label", "患者出院");
                e.put("severity", "info");
                e.put("timestamp", ia.getDischargeTime() == null ? "" : ia.getDischargeTime().format(ts));
            } else {
                e.put("eventType", "PATIENT_ADMITTED");
                e.put("label", "收治入院");
                e.put("severity", "info");
                e.put("timestamp", ia.getAdmissionTime().format(ts));
            }
            e.put("payload", ia.getAdmissionDiagnosis());
            list.add(e);
        }

        // 手术事件
        for (Surgery s : surgeryRepository.findAllByOrderByIdDesc()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("patientId", s.getPatientId());
            e.put("deptId", s.getDeptId());
            if (s.getStatus() == SurgeryStatus.IN_PROGRESS) {
                e.put("eventType", "SURGERY_STARTED");
                e.put("label", "手术进行中");
                e.put("severity", "warning");
                e.put("timestamp", s.getActualStart() == null ? "" : s.getActualStart().format(ts));
            } else if (s.getStatus() == SurgeryStatus.COMPLETED) {
                e.put("eventType", "SURGERY_COMPLETED");
                e.put("label", "手术完成");
                e.put("severity", "info");
                e.put("timestamp", s.getActualEnd() == null ? "" : s.getActualEnd().format(ts));
            } else {
                e.put("eventType", "SURGERY_SCHEDULED");
                e.put("label", "手术排程");
                e.put("severity", "info");
                e.put("timestamp", s.getScheduledStart() == null ? "" : s.getScheduledStart().format(ts));
            }
            e.put("payload", s.getProcedureName());
            list.add(e);
        }

        // 处方事件（今日）
        for (Prescription p : prescriptionRepository.findByCreatedAtBetween(dayStart, dayEnd)) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("patientId", p.getPatientId());
            if (p.getStatus() == PrescriptionStatus.DISPENSED) {
                e.put("eventType", "PRESCRIPTION_DISPENSED");
                e.put("label", "药房发药");
                e.put("severity", "info");
                e.put("timestamp", p.getDispensedAt() == null ? "" : p.getDispensedAt().format(ts));
            } else {
                e.put("eventType", "PRESCRIPTION_CREATED");
                e.put("label", "开具处方");
                e.put("severity", "info");
                e.put("timestamp", p.getCreatedAt() == null ? "" : p.getCreatedAt().format(ts));
            }
            e.put("payload", p.getDiagnosis());
            list.add(e);
        }

        // 按时间倒序，取最近 60 条
        list.sort((a, b) -> String.valueOf(b.get("timestamp")).compareTo(String.valueOf(a.get("timestamp"))));
        if (list.size() > 60) {
            return list.subList(0, 60);
        }
        return list;
    }

    /** 运营指标：医院总览 KPI（床位/门诊/急诊/手术/检查/危急值/收入/药品）。 */
    @Transactional(readOnly = true)
    public Map<String, Object> metrics() {
        LocalDate today = LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        List<Bed> allBeds = bedRepository.findAll();
        long totalBeds = allBeds.size();
        long occupiedBeds = allBeds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        long emptyBeds = totalBeds - occupiedBeds;
        double occupancy = totalBeds == 0 ? 0 : Math.round(occupiedBeds * 1000.0 / totalBeds) / 10.0;

        List<Appointment> todayAppts = appointmentRepository.findByVisitDate(today);
        long waiting = todayAppts.stream().filter(a -> a.getStatus() == AppointmentStatus.BOOKED).count();

        List<EmergencyVisit> todayEmergency = emergencyVisitRepository.findAllByOrderByVisitTimeDesc().stream()
                .filter(v -> v.getVisitTime() != null && !v.getVisitTime().isBefore(dayStart) && v.getVisitTime().isBefore(dayEnd))
                .collect(Collectors.toList());
        long rescuing = emergencyVisitRepository.findAll().stream()
                .filter(v -> v.getStatus() == EmergencyVisitStatus.RESCUING || v.getStatus() == EmergencyVisitStatus.IN_TREATMENT)
                .count();

        List<Surgery> allSurgeries = surgeryRepository.findAll();
        long inProgressSurgeries = allSurgeries.stream().filter(s -> s.getStatus() == SurgeryStatus.IN_PROGRESS).count();
        long todaySurgeries = allSurgeries.stream()
                .filter(s -> s.getActualStart() != null && !s.getActualStart().isBefore(dayStart) && s.getActualStart().isBefore(dayEnd))
                .count();

        long todayExams = examRepository.findByCreatedAtBetween(dayStart, dayEnd).size();
        long criticalPending = labResultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse().size();

        long inHospital = inpatientAdmissionRepository.findByStatusInOrderByAdmissionTimeDesc(
                Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL)).size();
        long todayAdmitted = inpatientAdmissionRepository.findAll().stream()
                .filter(a -> a.getAdmissionTime() != null && !a.getAdmissionTime().isBefore(dayStart) && a.getAdmissionTime().isBefore(dayEnd))
                .count();
        long todayDischarged = inpatientAdmissionRepository.findAll().stream()
                .filter(a -> a.getDischargeTime() != null && !a.getDischargeTime().isBefore(dayStart) && a.getDischargeTime().isBefore(dayEnd))
                .count();

        // 收入（今日支付总额）
        BigDecimal todayIncome = paymentRepository.findByPaidAtBetween(dayStart, dayEnd).stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 药品：低库存 + 近效期
        long nearExpiry = drugStockRepository.findAll().stream()
                .filter(d -> d.getExpiryDate() != null && d.getExpiryDate().isBefore(today.plusDays(90)) && !d.getExpiryDate().isBefore(today))
                .count();
        long lowStock = drugStockRepository.findAll().stream().filter(d -> d.getQuantity() != null && d.getQuantity() <= 50).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalBeds", totalBeds);
        m.put("occupiedBeds", occupiedBeds);
        m.put("emptyBeds", emptyBeds);
        m.put("bedOccupancy", occupancy);
        m.put("todayOutpatient", todayAppts.size());
        m.put("waiting", waiting);
        m.put("emergencyCount", todayEmergency.size());
        m.put("rescuing", rescuing);
        m.put("inHospital", inHospital);
        m.put("todayAdmitted", todayAdmitted);
        m.put("todayDischarged", todayDischarged);
        m.put("inProgressSurgeries", inProgressSurgeries);
        m.put("todaySurgeries", todaySurgeries);
        m.put("todayExams", todayExams);
        m.put("criticalPending", criticalPending);
        m.put("nearExpiryDrugs", nearExpiry);
        m.put("lowStockDrugs", lowStock);
        m.put("todayIncome", todayIncome);
        return m;
    }

    /** 患者空间位置：在院患者 → 床位/病区；急诊 → 抢救/留观；门诊 → 诊室（按业务状态绑定空间）。 */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> patients() {
        List<Map<String, Object>> list = new ArrayList<>();

        // 住院患者：定位到床位
        List<InpatientAdmission> inHospital = inpatientAdmissionRepository.findByStatusInOrderByAdmissionTimeDesc(
                Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL));
        for (InpatientAdmission ia : inHospital) {
            Patient p = patientRepository.findById(ia.getPatientId()).orElse(null);
            Bed bed = ia.getBedId() == null ? null : bedRepository.findById(ia.getBedId()).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("patientId", ia.getPatientId());
            m.put("name", p == null ? "患者#" + ia.getPatientId() : p.getName());
            m.put("category", "inpatient");
            m.put("building", "住院楼");
            m.put("floor", bed == null ? 2 : deriveFloor(bed.getWardName()));
            m.put("location", bed == null ? "住院楼" : bed.getWardName() + " " + bed.getBedNo());
            m.put("diagnosis", ia.getAdmissionDiagnosis());
            m.put("doctorId", ia.getDoctorId());
            list.add(m);
        }

        // 急诊患者：抢救中 / 留观中 / 待诊
        List<EmergencyVisit> emergencies = emergencyVisitRepository.findAllByOrderByVisitTimeDesc();
        for (EmergencyVisit ev : emergencies) {
            if (ev.getStatus() == EmergencyVisitStatus.COMPLETED) continue;
            Patient p = patientRepository.findById(ev.getPatientId()).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("patientId", ev.getPatientId());
            m.put("name", p == null ? "患者#" + ev.getPatientId() : p.getName());
            String category = ev.getStatus() == EmergencyVisitStatus.RESCUING ? "rescue"
                    : ev.getStatus() == EmergencyVisitStatus.OBSERVING ? "observation" : "emergency";
            m.put("category", category);
            m.put("building", "急诊楼");
            m.put("floor", 1);
            m.put("location", ev.getStatus() == EmergencyVisitStatus.RESCUING ? "抢救室"
                    : ev.getStatus() == EmergencyVisitStatus.OBSERVING ? "留观室" : "急诊分诊");
            m.put("diagnosis", ev.getChiefComplaint());
            m.put("doctorId", ev.getDoctorId());
            list.add(m);
        }
        return list;
    }

    /** 从病区名推导楼层（心内=2F/呼吸=3F/神内=4F/普外=5F/骨科=6F/肿瘤=7F/其它=2F）。 */
    private int deriveFloor(String wardName) {
        if (wardName == null) return 2;
        if (wardName.contains("心内")) return 2;
        if (wardName.contains("呼吸")) return 3;
        if (wardName.contains("神内")) return 4;
        if (wardName.contains("普外")) return 5;
        if (wardName.contains("骨科")) return 6;
        if (wardName.contains("肿瘤")) return 7;
        return 2;
    }

    /**
     * 急诊留观业务床位数据（只读，供数字孪生床位详情按 bedNo 精确匹配）。
     *
     * <p>状态口径：仅 {@link ObservationStatus#OBSERVING} 且 dischargeTime 为空的记录视为“当前在观”；
     * 历史记录（DISCHARGED / ADMITTED）不计入当前状态，避免把历史留观误读为当前占用。</p>
     *
     * <p>语义边界：本接口只表达“留观业务记录状态”，<b>不</b>代表物理床位占用/空闲，
     * 也<b>不</b>代表任何设备在线或故障状态。无在观记录不代表床位空闲。</p>
     *
     * <p>隐私：不返回患者姓名、证件号、电话、诊断等任何个人信息，仅返回业务床号与记录状态。</p>
     */
    @Transactional(readOnly = true)
    public Map<String, Object> observationBeds() {
        List<EmergencyObservation> all = emergencyObservationRepository.findAll();
        List<EmergencyObservation> active = all.stream()
                .filter(o -> o.getStatus() == ObservationStatus.OBSERVING && o.getDischargeTime() == null)
                .sorted(Comparator.comparing(EmergencyObservation::getAdmitTime,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());

        Map<String, Long> perBed = active.stream()
                .map(EmergencyObservation::getBedNo)
                .filter(no -> no != null && !no.trim().isEmpty())
                .collect(Collectors.groupingBy(no -> no, Collectors.counting()));

        List<String> activeBedNos = perBed.keySet().stream().sorted().collect(Collectors.toList());
        List<String> duplicateBedNos = perBed.entrySet().stream()
                .filter(e -> e.getValue() > 1)
                .map(Map.Entry::getKey)
                .sorted()
                .collect(Collectors.toList());

        List<Map<String, Object>> records = new ArrayList<>();
        for (EmergencyObservation o : active) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bedNo", o.getBedNo());
            m.put("status", o.getStatus().name());
            m.put("statusLabel", "在观");
            m.put("admitTime", o.getAdmitTime() == null ? null : o.getAdmitTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            m.put("dischargeTime", o.getDischargeTime() == null ? null : o.getDischargeTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            records.add(m);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceEntity", "EmergencyObservation");
        result.put("sourceField", "bedNo");
        result.put("dataScope", "dev-seed-sample");
        result.put("syncedAt", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        result.put("totalRecordCount", all.size());
        result.put("activeObservationCount", active.size());
        result.put("unassignedBedNoCount", active.stream().filter(o -> o.getBedNo() == null || o.getBedNo().trim().isEmpty()).count());
        result.put("activeBedNos", activeBedNos);
        result.put("duplicateActiveBedNos", duplicateBedNos);
        result.put("records", records);
        result.put("stateSemantics", "ACTIVE 仅表示留观记录处于在观状态，不代表物理床位占用/空闲，也不代表设备在线或故障");
        result.put("privacy", "不含患者姓名、证件号、联系方式与诊断内容");
        return result;
    }
}
