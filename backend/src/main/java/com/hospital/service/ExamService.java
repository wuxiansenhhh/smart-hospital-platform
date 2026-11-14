package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.Patient;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import com.hospital.dto.ExamCreateRequest;
import com.hospital.dto.ExamReportRequest;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 检查/检验（LIS/PACS/ECG）服务：开单 → 医技报告 → 临床调阅。
 */
@Service
@RequiredArgsConstructor
public class ExamService {

    private final ExamRequestRepository examRepository;
    private final VisitRepository visitRepository;
    private final PatientRepository patientRepository;
    private final ChargeItemRepository chargeItemRepository;

    /** 开单：生成申请单 + 检查费用。 */
    @Transactional
    public ExamRequest create(ExamCreateRequest req) {
        Visit visit = visitRepository.findById(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));

        ExamRequest exam = new ExamRequest();
        exam.setVisitId(visit.getId());
        exam.setPatientId(visit.getPatientId());
        exam.setDoctorId(visit.getDoctorId());
        exam.setExamType(req.getExamType());
        exam.setItemName(req.getItemName());
        exam.setClinicalNote(req.getClinicalNote());
        exam.setStatus(ExamStatus.ORDERED);
        exam.setFee(defaultFee(req.getExamType(), req.getFee()));
        exam.setExamNo(generateNo(req.getExamType()));
        examRepository.save(exam);

        ChargeItem charge = new ChargeItem();
        charge.setVisitId(visit.getId());
        charge.setPatientId(visit.getPatientId());
        charge.setCategory(ChargeItem.CAT_EXAM);
        charge.setItemName(req.getExamType().name() + "·" + req.getItemName());
        charge.setBizNo(exam.getExamNo());
        charge.setAmount(exam.getFee());
        charge.setStatus(ChargeStatus.UNPAID);
        chargeItemRepository.save(charge);

        fillNames(exam);
        return exam;
    }

    /** 提交报告（医技工作站）。 */
    @Transactional
    public ExamRequest report(Long id, ExamReportRequest req, Long reporterId) {
        ExamRequest exam = examRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));
        if (exam.getStatus() != ExamStatus.ORDERED) {
            throw new BusinessException("仅「已开单」状态可出报告，当前：" + exam.getStatus());
        }
        exam.setReportText(req.getReportText());
        exam.setReportConclusion(req.getReportConclusion());
        exam.setReporterId(reporterId);
        exam.setReportedAt(LocalDateTime.now());
        exam.setStatus(ExamStatus.REPORTED);
        examRepository.save(exam);
        fillNames(exam);
        return exam;
    }

    @Transactional(readOnly = true)
    public ExamRequest get(Long id) {
        ExamRequest exam = examRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));
        fillNames(exam);
        return exam;
    }

    /** 医技待执行列表。 */
    @Transactional(readOnly = true)
    public List<ExamRequest> listPending(ExamType type) {
        // 返回所有非终态（ORDERED/COLLECTED/RECEIVED/IN_PROGRESS）+ 已出报告的
        // 这样医技工作站能看到完整的工作列表
        List<ExamRequest> all = type == null
                ? examRepository.findAll()
                : examRepository.findByExamTypeOrderByCreatedAtDesc(type);
        return all.stream()
                .filter(e -> e.getStatus() != ExamStatus.CANCELLED)
                .sorted((a, b) -> {
                    // 未完成的排前面
                    boolean aDone = a.getStatus() == ExamStatus.REPORTED;
                    boolean bDone = b.getStatus() == ExamStatus.REPORTED;
                    if (aDone != bDone) return aDone ? 1 : -1;
                    return a.getCreatedAt().compareTo(b.getCreatedAt());
                })
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ExamRequest> listByVisit(Long visitId) {
        return examRepository.findByVisitId(visitId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ExamRequest> listByPatient(Long patientId) {
        return examRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .peek(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 默认费用：LIS 45 / PACS 240 / ECG 60。 */
    private BigDecimal defaultFee(ExamType type, BigDecimal fee) {
        if (fee != null) {
            return fee;
        }
        switch (type) {
            case LIS: return new BigDecimal("45.00");
            case PACS: return new BigDecimal("240.00");
            case ECG: return new BigDecimal("60.00");
            default: return BigDecimal.ZERO;
        }
    }

    private String generateNo(ExamType type) {
        String prefix = type == ExamType.LIS ? "L" : type == ExamType.PACS ? "P" : "E";
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private void fillNames(ExamRequest exam) {
        patientRepository.findById(exam.getPatientId()).ifPresent((Patient p) -> exam.setPatientName(p.getName()));
    }
}
