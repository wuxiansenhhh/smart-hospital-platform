package com.hospital.service;

import com.hospital.domain.Appointment;
import com.hospital.domain.Department;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.DrugStock;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.Prescription;
import com.hospital.domain.Surgery;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.dto.DashboardStatsVO;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DrugStockRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.SurgeryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数据驾驶舱统计服务（真实库表聚合）。
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AppointmentRepository appointmentRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ExamRequestRepository examRepository;
    private final ChargeItemRepository chargeItemRepository;
    private final DepartmentRepository departmentRepository;
    private final InpatientAdmissionRepository admissionRepository;
    private final EmergencyVisitRepository emergencyVisitRepository;
    private final SurgeryRepository surgeryRepository;
    private final DrugStockRepository drugStockRepository;

    @Transactional(readOnly = true)
    public DashboardStatsVO stats() {
        LocalDate today = LocalDate.now();
        DashboardStatsVO vo = new DashboardStatsVO();

        // 今日门诊
        List<Appointment> todayAppts = appointmentRepository.findByVisitDate(today);
        vo.setTodayRegistrations(todayAppts.size());
        vo.setTodayVisits(todayAppts.stream()
                .filter(a -> a.getStatus() == AppointmentStatus.VISITED)
                .count());

        // 今日处方 / 检查
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        vo.setTodayPrescriptions(prescriptionRepository.findByCreatedAtBetween(dayStart, dayEnd).size());
        vo.setTodayExams(examRepository.findByCreatedAtBetween(dayStart, dayEnd).size());

        // 收入与欠费
        vo.setTodayIncome(chargeItemRepository.sumAmountByStatusAndPaidAtBetween(ChargeStatus.PAID, dayStart, dayEnd));
        if (vo.getTodayIncome() == null) {
            vo.setTodayIncome(BigDecimal.ZERO);
        }
        vo.setUnpaidCount(chargeItemRepository.countByStatus(ChargeStatus.UNPAID));

        // 住院 / 急诊 / 手术 / 药库效期（跨模块实时统计）
        vo.setInHospitalCount(admissionRepository
                .findByStatusInOrderByAdmissionTimeDesc(java.util.Arrays.asList(
                        AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL))
                .size());
        vo.setEmergencyWaiting(emergencyVisitRepository.findAll().stream()
                .filter(v -> v.getStatus() == EmergencyVisitStatus.WAITING)
                .count());
        vo.setOngoingSurgeries(surgeryRepository.findAll().stream()
                .filter(s -> s.getStatus() == SurgeryStatus.IN_PROGRESS || s.getStatus() == SurgeryStatus.IN_PACU)
                .count());
        vo.setNearExpiryBatches(drugStockRepository.findAll().stream()
                .filter(s -> s.getQuantity() != null && s.getQuantity() > 0
                        && s.getExpiryDate() != null && s.getExpiryDate().isBefore(today.plusDays(180)))
                .count());

        // 科室排行（今日预约按科室聚合，取 Top5）
        Map<Long, Long> byDept = todayAppts.stream()
                .collect(Collectors.groupingBy(Appointment::getDeptId, Collectors.counting()));
        vo.setDeptRank(byDept.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(5)
                .map(e -> {
                    String name = departmentRepository.findById(e.getKey())
                            .map(Department::getName)
                            .orElse("科室#" + e.getKey());
                    return new DashboardStatsVO.DeptRank(name, e.getValue());
                })
                .collect(Collectors.toList()));

        // 近7日门诊趋势
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long count = appointmentRepository.findByVisitDateBetween(d.atStartOfDay().toLocalDate(), d).size();
            vo.getTrend().add(new DashboardStatsVO.TrendPoint(d.format(fmt), count));
        }
        return vo;
    }
}
