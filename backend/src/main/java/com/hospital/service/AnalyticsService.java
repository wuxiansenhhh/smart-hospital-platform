package com.hospital.service;

import com.hospital.domain.Appointment;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Department;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.AppointmentStatus;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.dto.AnalyticsVO;
import com.hospital.repository.AppointmentRepository;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 运营决策分析服务：趋势 / 科室运营 / 简化 DRG。
 *
 * <p>DRG 为简化演示口径：按出院诊断（未出院用入院诊断）分组，
 * 费用按患者全部费用归集（非单次住院费用），正式 DRG 入组器待后续版本。</p>
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final AppointmentRepository appointmentRepository;
    private final ChargeItemRepository chargeItemRepository;
    private final DepartmentRepository departmentRepository;
    private final InpatientAdmissionRepository admissionRepository;

    @Transactional(readOnly = true)
    public AnalyticsVO overview() {
        AnalyticsVO vo = new AnalyticsVO();
        LocalDate today = LocalDate.now();

        // 近 14 天趋势：预约量 + 收入
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = 13; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            AnalyticsVO.TrendRow row = new AnalyticsVO.TrendRow(d.format(fmt));
            row.setAppointments(appointmentRepository.findByVisitDateBetween(d, d).size());
            BigDecimal income = chargeItemRepository.sumAmountByStatusAndPaidAtBetween(
                    ChargeStatus.PAID, d.atStartOfDay(), d.plusDays(1).atStartOfDay());
            row.setIncome(income == null ? BigDecimal.ZERO : income);
            vo.getTrend().add(row);
        }

        // 科室运营（近 30 天）
        LocalDate from = today.minusDays(29);
        List<Appointment> appts = appointmentRepository.findByVisitDateBetween(from, today);
        List<InpatientAdmission> inHospital = admissionRepository.findByStatusInOrderByAdmissionTimeDesc(
                java.util.Arrays.asList(AdmissionStatus.ADMITTED, AdmissionStatus.IN_HOSPITAL));

        Map<Long, List<Appointment>> byDept = appts.stream()
                .collect(Collectors.groupingBy(Appointment::getDeptId));
        for (Map.Entry<Long, List<Appointment>> e : byDept.entrySet()) {
            AnalyticsVO.DeptOpsRow row = new AnalyticsVO.DeptOpsRow(
                    departmentRepository.findById(e.getKey()).map(Department::getName)
                            .orElse("科室#" + e.getKey()));
            row.setAppointments(e.getValue().size());
            row.setVisits(e.getValue().stream()
                    .filter(a -> a.getStatus() == AppointmentStatus.VISITED).count());
            row.setInHospital(inHospital.stream().filter(a -> a.getDeptId().equals(e.getKey())).count());
            vo.getDeptOps().add(row);
        }
        vo.getDeptOps().sort((a, b) -> Long.compare(b.getAppointments(), a.getAppointments()));

        // 简化 DRG：按诊断分组
        List<InpatientAdmission> allAdmissions = admissionRepository.findAll();
        // 患者累计费用（简化：患者维度归集）
        Map<Long, BigDecimal> costByPatient = chargeItemRepository.findAll().stream()
                .collect(Collectors.groupingBy(ChargeItem::getPatientId,
                        Collectors.reducing(BigDecimal.ZERO, ChargeItem::getAmount, BigDecimal::add)));

        Map<String, List<InpatientAdmission>> byDx = allAdmissions.stream()
                .collect(Collectors.groupingBy(a -> {
                    String dx = a.getDischargeDiagnosis();
                    if (dx == null || dx.trim().isEmpty()) {
                        dx = a.getAdmissionDiagnosis() + "（在院）";
                    }
                    return dx;
                }));
        for (Map.Entry<String, List<InpatientAdmission>> e : byDx.entrySet()) {
            AnalyticsVO.DrgRow row = new AnalyticsVO.DrgRow();
            row.setDiagnosis(e.getKey());
            row.setCaseCount(e.getValue().size());
            double totalDays = e.getValue().stream().mapToDouble(a -> {
                LocalDateTime start = a.getAdmissionTime();
                LocalDateTime end = a.getDischargeTime() != null ? a.getDischargeTime() : LocalDateTime.now();
                return Math.max(1, ChronoUnit.HOURS.between(start, end) / 24.0);
            }).sum();
            row.setAvgDays(Math.round(totalDays / e.getValue().size() * 10) / 10.0);
            row.setTotalCost(e.getValue().stream()
                    .map(a -> costByPatient.getOrDefault(a.getPatientId(), BigDecimal.ZERO))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            vo.getDrg().add(row);
        }
        vo.getDrg().sort((a, b) -> Integer.compare(b.getCaseCount(), a.getCaseCount()));
        return vo;
    }
}
