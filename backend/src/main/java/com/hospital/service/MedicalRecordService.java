package com.hospital.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.common.BusinessException;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.MedicalRecord;
import com.hospital.domain.Visit;
import com.hospital.domain.enums.VisitStatus;
import com.hospital.dto.EmrQcVO;
import com.hospital.dto.EmrSaveRequest;
import com.hospital.dto.MedicalRecordVO;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.MedicalRecordRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 电子病历服务：保存病历（联动 AI 质控）、按患者/就诊查询。
 *
 * <p>质控联动：保存时拼接病历全文送 AI 质控，评分与问题明细随病历持久化；
 * AI 服务不可用时自动降级（评分100），不阻断诊疗主流程。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MedicalRecordService {

    private final MedicalRecordRepository recordRepository;
    private final VisitRepository visitRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 保存病历：AI 质控 → 落库 → 自动结束就诊。
     *
     * @return 病历视图（含质控结果）
     */
    @Transactional
    public MedicalRecordVO save(EmrSaveRequest req) {
        Visit visit = visitRepository.findById(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));

        MedicalRecord record = new MedicalRecord();
        record.setVisitId(visit.getId());
        record.setPatientId(visit.getPatientId());
        record.setDoctorId(visit.getDoctorId());
        record.setChiefComplaint(req.getChiefComplaint());
        record.setPresentIllness(req.getPresentIllness());
        record.setPastHistory(req.getPastHistory());
        record.setPhysicalExam(req.getPhysicalExam());
        record.setDiagnosis(req.getDiagnosis());
        record.setPlan(req.getPlan());
        record.setRecordNo(generateRecordNo());

        // AI 病历质控（失败自动降级）
        EmrQcVO qc = aiClient.emrQc(buildEmrText(record));
        record.setAiQcScore(qc.getScore());
        try {
            record.setAiQcIssues(objectMapper.writeValueAsString(qc.getIssues()));
        } catch (Exception e) {
            record.setAiQcIssues("[]");
        }
        if (!qc.isAiAvailable()) {
            log.warn("AI 服务不可用，病历质控降级为默认通过: recordNo={}", record.getRecordNo());
        }

        recordRepository.save(record);

        // 病历保存即视为就诊完成
        if (visit.getStatus() == VisitStatus.IN_PROGRESS) {
            visit.setStatus(VisitStatus.COMPLETED);
            visit.setEndedAt(LocalDateTime.now());
            visitRepository.save(visit);
        }
        return toVO(record, qc);
    }

    @Transactional(readOnly = true)
    public MedicalRecordVO get(Long id) {
        MedicalRecord record = recordRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "病历不存在"));
        return toVO(record, null);
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordVO> listByPatient(Long patientId) {
        return recordRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .map(r -> toVO(r, null))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordVO> listByVisit(Long visitId) {
        return recordRepository.findByVisitId(visitId).stream()
                .map(r -> toVO(r, null))
                .collect(Collectors.toList());
    }

    /** 拼接病历全文（送 AI 质控用）。 */
    private String buildEmrText(MedicalRecord r) {
        StringBuilder sb = new StringBuilder();
        sb.append("主诉：").append(nullSafe(r.getChiefComplaint())).append("。");
        if (r.getPresentIllness() != null && !r.getPresentIllness().trim().isEmpty()) {
            sb.append("现病史：").append(r.getPresentIllness()).append("。");
        }
        if (r.getPastHistory() != null && !r.getPastHistory().trim().isEmpty()) {
            sb.append("既往史：").append(r.getPastHistory()).append("。");
        }
        if (r.getPhysicalExam() != null && !r.getPhysicalExam().trim().isEmpty()) {
            sb.append("查体：").append(r.getPhysicalExam()).append("。");
        }
        sb.append("诊断：").append(nullSafe(r.getDiagnosis())).append("。");
        if (r.getPlan() != null && !r.getPlan().trim().isEmpty()) {
            sb.append("处置：").append(r.getPlan()).append("。");
        }
        return sb.toString();
    }

    private MedicalRecordVO toVO(MedicalRecord r, EmrQcVO qc) {
        MedicalRecordVO vo = new MedicalRecordVO();
        vo.setId(r.getId());
        vo.setRecordNo(r.getRecordNo());
        vo.setVisitId(r.getVisitId());
        vo.setPatientId(r.getPatientId());
        vo.setDoctorId(r.getDoctorId());
        vo.setChiefComplaint(r.getChiefComplaint());
        vo.setPresentIllness(r.getPresentIllness());
        vo.setPastHistory(r.getPastHistory());
        vo.setPhysicalExam(r.getPhysicalExam());
        vo.setDiagnosis(r.getDiagnosis());
        vo.setPlan(r.getPlan());
        vo.setAiQcScore(r.getAiQcScore());
        vo.setCreatedAt(r.getCreatedAt());

        // AI 质控明细：优先用刚返回的 qc，否则从持久化 JSON 解析
        if (qc != null) {
            vo.setAiIssues(qc.getIssues());
        } else {
            vo.setAiIssues(parseIssues(r.getAiQcIssues()));
        }

        // 关联名称
        patientRepository.findById(r.getPatientId())
                .ifPresent(p -> vo.setPatientName(p.getName()));
        doctorRepository.findById(r.getDoctorId())
                .ifPresent((Doctor d) -> vo.setDoctorName(d.getName()));
        visitRepository.findById(r.getVisitId())
                .flatMap(v -> departmentRepository.findById(v.getDeptId()))
                .map(Department::getName)
                .ifPresent(vo::setDeptName);
        return vo;
    }

    private List<EmrQcVO.Issue> parseIssues(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<EmrQcVO.Issue>>() { });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** 病历号：MR + yyyyMMddHHmmssSSS。 */
    private String generateRecordNo() {
        return "MR" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private String nullSafe(String s) {
        return s == null ? "" : s;
    }
}
