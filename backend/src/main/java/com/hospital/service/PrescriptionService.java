package com.hospital.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.common.BusinessException;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Department;
import com.hospital.domain.Drug;
import com.hospital.domain.Patient;
import com.hospital.domain.Prescription;
import com.hospital.domain.PrescriptionItem;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.dto.PrescriptionCreateRequest;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DrugRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.PrescriptionRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 处方服务：开方（库存扣减 + 合理用药审核 + 药费生成）、发药、查询。
 *
 * <p>库存策略（Phase 3 简化）：开方即扣库存，发药仅变更处方状态；作废/退药时回补库存。</p>
 */
@Service
@RequiredArgsConstructor
public class PrescriptionService {

    private final PrescriptionRepository prescriptionRepository;
    private final DrugRepository drugRepository;
    private final VisitRepository visitRepository;
    private final PatientRepository patientRepository;
    private final DepartmentRepository departmentRepository;
    private final ChargeItemRepository chargeItemRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 开具处方：校验库存 → 扣减 → 合理用药审核 → 生成药费。
     */
    @Transactional
    public Prescription create(PrescriptionCreateRequest req, Long doctorId) {
        Visit visit = visitRepository.findById(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));

        Prescription rx = new Prescription();
        rx.setVisitId(visit.getId());
        rx.setPatientId(visit.getPatientId());
        rx.setDoctorId(doctorId);
        rx.setPrescriptionNo(generateNo("RX"));
        rx.setStatus(PrescriptionStatus.CREATED);

        BigDecimal total = BigDecimal.ZERO;
        List<PrescriptionItem> entities = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int antibioticCount = 0;

        for (PrescriptionCreateRequest.ItemRequest item : req.getItems()) {
            Drug drug = drugRepository.findById(item.getDrugId())
                    .orElseThrow(() -> new BusinessException(404, "药品不存在: id=" + item.getDrugId()));
            if (drug.getStock() == null || drug.getStock() < item.getQuantity()) {
                throw new BusinessException("药品库存不足: " + drug.getName()
                        + "（库存 " + (drug.getStock() == null ? 0 : drug.getStock()) + "，需 " + item.getQuantity() + "）");
            }

            // 扣库存
            drug.setStock(drug.getStock() - item.getQuantity());
            drugRepository.save(drug);

            BigDecimal amount = drug.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            total = total.add(amount);

            PrescriptionItem pi = new PrescriptionItem();
            pi.setPrescription(rx);
            pi.setDrugId(drug.getId());
            pi.setDrugName(drug.getName());
            pi.setDrugSpec(buildSpec(drug));
            pi.setQuantity(item.getQuantity());
            pi.setUsage(item.getUsage());
            pi.setDosage(item.getDosage());
            pi.setFrequency(item.getFrequency());
            pi.setDays(item.getDays());
            pi.setUnitPrice(drug.getPrice());
            pi.setAmount(amount);
            entities.add(pi);

            // 合理用药规则（Phase 3 内置规则，可扩展为调用 /ai/medication-review）
            if (drug.getAntibioticLevel() != null && drug.getAntibioticLevel() > 0) {
                antibioticCount++;
                if (drug.getAntibioticLevel() >= 3) {
                    warnings.add("【HIGH】" + drug.getName() + " 为特殊使用级抗菌药物，需会诊审批后方可使用");
                }
            }
            if (drug.getName().contains("华法林")) {
                warnings.add("【HIGH】华法林与阿司匹林等抗血小板药存在相互作用风险，注意监测 INR");
            }
            if (drug.getName().contains("地塞米松")) {
                warnings.add("【MEDIUM】长期使用糖皮质激素不可骤停，请关注减量方案");
            }
        }

        if (antibioticCount >= 2) {
            warnings.add("【MEDIUM】处方含 " + antibioticCount + " 种抗菌药物联合使用，请审核联用指征");
        }

        rx.setItems(entities);
        rx.setTotalAmount(total);
        rx.setReviewNotes(toJson(warnings));
        prescriptionRepository.save(rx);

        // 生成药费
        ChargeItem charge = new ChargeItem();
        charge.setVisitId(visit.getId());
        charge.setPatientId(visit.getPatientId());
        charge.setCategory(ChargeItem.CAT_DRUG);
        charge.setItemName("药费·" + rx.getPrescriptionNo());
        charge.setBizNo(rx.getPrescriptionNo());
        charge.setAmount(total);
        charge.setStatus(ChargeStatus.UNPAID);
        chargeItemRepository.save(charge);

        fillNames(rx);
        return rx;
    }

    /** 药房发药。 */
    @Transactional
    public Prescription dispense(Long id) {
        Prescription rx = prescriptionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
        if (rx.getStatus() != PrescriptionStatus.CREATED) {
            throw new BusinessException("仅「已开具」状态可发药，当前：" + rx.getStatus());
        }
        rx.setStatus(PrescriptionStatus.DISPENSED);
        prescriptionRepository.save(rx);
        fillNames(rx);
        return rx;
    }

    /** 作废处方（回补库存 + 冲销费用）。 */
    @Transactional
    public Prescription cancel(Long id) {
        Prescription rx = prescriptionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
        if (rx.getStatus() != PrescriptionStatus.CREATED) {
            throw new BusinessException("仅「已开具」状态可作废");
        }
        for (PrescriptionItem item : rx.getItems()) {
            drugRepository.findById(item.getDrugId()).ifPresent(d -> {
                d.setStock(d.getStock() + item.getQuantity());
                drugRepository.save(d);
            });
        }
        rx.setStatus(PrescriptionStatus.CANCELLED);
        prescriptionRepository.save(rx);

        chargeItemRepository.findByVisitIdOrderByCreatedAtAsc(rx.getVisitId()).stream()
                .filter(c -> rx.getPrescriptionNo().equals(c.getBizNo()) && c.getStatus() == ChargeStatus.UNPAID)
                .forEach(c -> {
                    c.setStatus(ChargeStatus.REFUNDED);
                    chargeItemRepository.save(c);
                });
        fillNames(rx);
        return rx;
    }

    @Transactional(readOnly = true)
    public Prescription get(Long id) {
        Prescription rx = prescriptionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
        fillNames(rx);
        return rx;
    }

    @Transactional(readOnly = true)
    public List<Prescription> listByPatient(Long patientId) {
        return prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Prescription> listByVisit(Long visitId) {
        return prescriptionRepository.findByVisitId(visitId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 药房待发药列表。 */
    @Transactional(readOnly = true)
    public List<Prescription> listPending() {
        return prescriptionRepository.findByStatusOrderByCreatedAtAsc(PrescriptionStatus.CREATED).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    private String buildSpec(Drug d) {
        return (d.getSpec() == null ? "" : d.getSpec()) + (d.getUnit() == null ? "" : "/" + d.getUnit());
    }

    private String toJson(List<String> warnings) {
        if (warnings.isEmpty()) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(warnings);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private String generateNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private void fillNames(Prescription rx) {
        patientRepository.findById(rx.getPatientId()).ifPresent((Patient p) -> rx.setPatientName(p.getName()));
        if (rx.getVisitId() != null) {
            visitRepository.findById(rx.getVisitId()).ifPresent(v ->
                    departmentRepository.findById(v.getDeptId())
                            .map(Department::getName)
                            .ifPresent(rx::setDeptName));
        }
    }
}
