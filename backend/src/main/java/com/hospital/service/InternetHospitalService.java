package com.hospital.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.domain.ConsultSession;
import com.hospital.domain.Drug;
import com.hospital.domain.Prescription;
import com.hospital.domain.PrescriptionItem;
import com.hospital.domain.PrescriptionTemplate;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.repository.ConsultSessionRepository;
import com.hospital.repository.DrugRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.PrescriptionTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 互联网医院服务：线上问诊 + 处方模板 + 电子处方流转 + AI 辅助开方。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InternetHospitalService {

    private final ConsultSessionRepository sessionRepo;
    private final PrescriptionTemplateRepository templateRepo;
    private final PrescriptionRepository prescriptionRepo;
    private final DrugRepository drugRepo;
    private final ObjectMapper om = new ObjectMapper();

    // ========== 线上问诊 ==========

    @Transactional
    public ConsultSession createSession(Long patientId, Long doctorId, String chiefComplaint, String symptoms) {
        ConsultSession s = new ConsultSession();
        s.setSessionNo("IH" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        s.setPatientId(patientId);
        s.setDoctorId(doctorId);
        s.setChiefComplaint(chiefComplaint);
        s.setSymptoms(symptoms);
        s.setStatus("PENDING");
        return sessionRepo.save(s);
    }

    @Transactional
    public ConsultSession completeSession(Long sessionId, String diagnosis, String treatmentPlan, Long prescriptionId) {
        ConsultSession s = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("问诊会话不存在"));
        s.setStatus("COMPLETED");
        s.setDiagnosis(diagnosis);
        s.setTreatmentPlan(treatmentPlan);
        s.setPrescriptionId(prescriptionId);
        s.setEndedAt(LocalDateTime.now());
        return sessionRepo.save(s);
    }

    public List<ConsultSession> listMySessions(Long doctorId) {
        return sessionRepo.findByDoctorIdAndStatusOrderByCreatedAtDesc(doctorId, "PENDING");
    }

    public List<ConsultSession> listAllSessions() {
        return sessionRepo.findAllByOrderByCreatedAtDesc();
    }

    // ========== 处方模板 ==========

    public List<PrescriptionTemplate> listTemplates(String category, String keyword) {
        List<PrescriptionTemplate> all;
        if (keyword != null && !keyword.isEmpty()) {
            all = templateRepo.findByApplicableDiseaseContainingOrderByUsageCountDesc(keyword);
        } else if (category != null && !category.isEmpty()) {
            all = templateRepo.findByCategoryOrderByUsageCountDesc(category);
        } else {
            all = templateRepo.findAll();
        }
        return all.stream()
                .sorted((a, b) -> Integer.compare(
                        b.getUsageCount() == null ? 0 : b.getUsageCount(),
                        a.getUsageCount() == null ? 0 : a.getUsageCount()))
                .collect(Collectors.toList());
    }

    @Transactional
    public PrescriptionTemplate createTemplate(PrescriptionTemplate t) {
        if (t.getUsageCount() == null) t.setUsageCount(0);
        return templateRepo.save(t);
    }

    @Transactional
    public void applyTemplate(Long templateId, Long prescriptionId) {
        PrescriptionTemplate tpl = templateRepo.findById(templateId)
                .orElseThrow(() -> new RuntimeException("模板不存在"));
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));

        p.getItems().clear();
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = om.readValue(tpl.getItemsJson(), List.class);
            BigDecimal total = BigDecimal.ZERO;
            for (Map<String, Object> m : items) {
                Drug d = drugRepo.findById(((Number) m.get("drugId")).longValue()).orElse(null);
                if (d == null) continue;
                PrescriptionItem item = new PrescriptionItem();
                item.setPrescription(p);
                item.setDrugId(d.getId());
                item.setDrugName(d.getName());
                item.setDrugSpec(d.getSpec());
                int qty = ((Number) m.getOrDefault("quantity", 1)).intValue();
                item.setQuantity(qty);
                item.setDosage((String) m.getOrDefault("dosage", ""));
                item.setFrequency((String) m.getOrDefault("frequency", "QD"));
                // "duration": "7天" → 7
                String dur = (String) m.getOrDefault("duration", "7天");
                try {
                    item.setDays(Integer.parseInt(dur.replaceAll("[^0-9]", "")));
                } catch (Exception e) {
                    item.setDays(7);
                }
                item.setUnitPrice(d.getPrice());
                BigDecimal amt = d.getPrice().multiply(BigDecimal.valueOf(qty));
                item.setAmount(amt);
                p.getItems().add(item);
                total = total.add(amt);
            }
            p.setTotalAmount(total);
            prescriptionRepo.save(p);
        } catch (Exception e) {
            log.error("应用模板失败", e);
        }
        tpl.setUsageCount((tpl.getUsageCount() == null ? 0 : tpl.getUsageCount()) + 1);
        templateRepo.save(tpl);
    }

    // ========== 电子处方流转 ==========

    @Transactional
    public Prescription submit(Long prescriptionId) {
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));
        if (p.getStatus() != PrescriptionStatus.CREATED) {
            throw new RuntimeException("当前状态不允许提交：" + p.getStatus());
        }
        p.setStatus(PrescriptionStatus.SUBMITTED);
        return prescriptionRepo.save(p);
    }

    @Transactional
    public Prescription markPaid(Long prescriptionId) {
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));
        p.setStatus(PrescriptionStatus.PAID);
        p.setPaidAt(LocalDateTime.now());
        return prescriptionRepo.save(p);
    }

    @Transactional
    public Prescription review(Long prescriptionId, String reviewer, String notes) {
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));
        p.setStatus(PrescriptionStatus.REVIEWED);
        p.setReviewBy(reviewer);
        p.setReviewAt(LocalDateTime.now());
        p.setReviewNotes(notes);
        return prescriptionRepo.save(p);
    }

    @Transactional
    public Prescription startDispensing(Long prescriptionId) {
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));
        p.setStatus(PrescriptionStatus.DISPENSING);
        return prescriptionRepo.save(p);
    }

    @Transactional
    public Prescription dispense(Long prescriptionId) {
        Prescription p = prescriptionRepo.findById(prescriptionId)
                .orElseThrow(() -> new RuntimeException("处方不存在"));
        p.setStatus(PrescriptionStatus.DISPENSED);
        p.setDispensedAt(LocalDateTime.now());
        return prescriptionRepo.save(p);
    }

    @Transactional(readOnly = true)
    public List<Prescription> listByStatuses(List<PrescriptionStatus> statuses) {
        List<Prescription> all = prescriptionRepo.findAll();
        log.info("listByStatuses: findAll 总处方数={}, 过滤状态数={}", all.size(), statuses.size());
        List<Prescription> filtered = all.stream()
                .filter(p -> statuses.contains(p.getStatus()))
                .collect(Collectors.toList());
        // 在 Session 内触发懒加载
        filtered.forEach(p -> p.getItems().size());
        return filtered;
    }

    // ========== AI 辅助开方 ==========

    public List<Drug> recommendDrugs(String diagnosis) {
        List<Drug> all = drugRepo.findAll();
        String d = diagnosis == null ? "" : diagnosis;
        return all.stream()
                .filter(drug -> {
                    String hint = drug.getName() + " "
                            + (drug.getCategory() != null ? drug.getCategory() : "") + " "
                            + (drug.getSpec() != null ? drug.getSpec() : "");
                    if (d.contains("高血压") && (hint.contains("硝苯地平") || hint.contains("缬沙坦")
                            || hint.contains("氨氯地平") || hint.contains("降压"))) return true;
                    if (d.contains("糖尿病") && (hint.contains("二甲双胍") || hint.contains("格列")
                            || hint.contains("胰岛素") || hint.contains("降糖"))) return true;
                    if (d.contains("感冒") || d.contains("发热") || d.contains("上感"))
                        return hint.contains("对乙酰氨基酚") || hint.contains("布洛芬")
                                || hint.contains("连花清瘟") || hint.contains("感冒");
                    if (d.contains("胃炎") || d.contains("消化"))
                        return hint.contains("奥美拉唑") || hint.contains("多潘立酮")
                                || hint.contains("胃");
                    if (d.contains("咳嗽") || d.contains("支气管炎") || d.contains("感染"))
                        return hint.contains("头孢") || hint.contains("阿莫西林")
                                || hint.contains("氨溴索") || hint.contains("川贝");
                    return false;
                })
                .limit(12)
                .collect(Collectors.toList());
    }
}
