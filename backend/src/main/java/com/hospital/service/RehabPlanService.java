package com.hospital.service;

import com.hospital.domain.FollowupTask;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.RehabPlan;
import com.hospital.repository.FollowupTaskRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.RehabPlanRepository;
import com.hospital.service.InpatientService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 康复计划 + 随访任务管理服务。
 * 1. generateRehabPlan：调用 FastAPI 生成康复计划 → 持久化 → 创建 3/7/14/30 天随访任务
 * 2. listRehabPlans：查询康复计划
 * 3. submitFollowupFeedback：患者反馈 → 异常检测 → 更新任务状态
 * 4. getPendingAlerts：获取异常预警（给医生端）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RehabPlanService {

    private final RehabPlanRepository rehabRepo;
    private final FollowupTaskRepository followupRepo;
    private final InpatientAdmissionRepository admissionRepo;

    @Value("${app.ai-service-url:http://localhost:8000}")
    private String aiServiceUrl;

    private final RestTemplate restTemplate = buildRestTemplate();

    private static RestTemplate buildRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(15000);
        return new RestTemplate(f);
    }

    /**
     * 为出院患者生成 AI 康复计划 + 自动创建 4 个随访任务。
     */
    @Transactional
    public RehabPlan generateRehabPlan(Long admissionId) {
        InpatientAdmission admission = admissionRepo.findById(admissionId)
                .orElseThrow(() -> new IllegalArgumentException("入院记录不存在: " + admissionId));

        // 查是否已有康复计划
        rehabRepo.findByAdmissionId(admissionId).ifPresent(existing -> {
            throw new IllegalStateException("该出院患者已生成康复计划（ID=" + existing.getId() + "）");
        });

        String dischargeDiagnosis = admission.getDischargeDiagnosis() != null
                ? admission.getDischargeDiagnosis() : admission.getAdmissionDiagnosis();

        // 调用 FastAPI 生成康复计划
        Map<String, Object> aiResult = callAI(admission.getPatientId(), dischargeDiagnosis, admission.getDischargeSummary());

        RehabPlan plan = new RehabPlan();
        plan.setPatientId(admission.getPatientId());
        plan.setAdmissionId(admissionId);
        plan.setDischargeDiagnosis(dischargeDiagnosis);
        plan.setMode((String) aiResult.get("mode"));

        @SuppressWarnings("unchecked")
        Map<String, Object> r = (Map<String, Object>) aiResult.get("result");
        if (r != null) {
            plan.setMedicationPlan((String) r.get("medicationPlan"));
            plan.setRevisitDate((String) r.get("revisitDate"));
            plan.setRevisitDept((String) r.get("revisitDept"));
            plan.setDietAdvice((String) r.get("dietAdvice"));
            plan.setExerciseAdvice((String) r.get("exerciseAdvice"));
            plan.setPrecautions((String) r.get("precautions"));
        }
        plan = rehabRepo.save(plan);

        // 自动生成 4 个随访任务（基于出院时间或现在）
        LocalDateTime baseTime = admission.getDischargeTime() != null
                ? admission.getDischargeTime() : LocalDateTime.now();
        int[] nodes = {3, 7, 14, 30};
        for (int days : nodes) {
            FollowupTask task = new FollowupTask();
            task.setPatientId(admission.getPatientId());
            task.setRehabPlanId(plan.getId());
            task.setDaysAfterDischarge(days);
            task.setScheduledTime(baseTime.plusDays(days));
            task.setTaskType(days >= 14 ? "REVISIT_REMIND" : "SYMPTOM_CHECK");
            task.setTaskContent(buildFollowupMessage(days, plan.getRevisitDept(), plan.getRevisitDate()));
            followupRepo.save(task);
        }

        log.info("康复计划生成: planId={}, admissionId={}, 随访任务={}", plan.getId(), admissionId, nodes.length);
        return plan;
    }

    /** 手动为已有出院记录生成（跳过重复校验） */
    @Transactional
    public RehabPlan regenerateRehabPlan(Long admissionId) {
        // 如果已存在先删
        rehabRepo.findByAdmissionId(admissionId).ifPresent(existing -> {
            followupRepo.findByRehabPlanIdOrderByScheduledTimeAsc(existing.getId())
                    .forEach(t -> followupRepo.delete(t));
            rehabRepo.delete(existing);
        });
        return generateRehabPlan(admissionId);
    }

    public List<RehabPlan> listRehabPlans(Long patientId) {
        if (patientId != null) return rehabRepo.findByPatientIdOrderByCreatedAtDesc(patientId);
        return rehabRepo.findAll();
    }

    public RehabPlan getRehabPlan(Long id) {
        return rehabRepo.findById(id).orElseThrow(() -> new IllegalArgumentException("康复计划不存在: " + id));
    }

    public List<FollowupTask> listFollowupTasks(Long planId) {
        if (planId != null) return followupRepo.findByRehabPlanIdOrderByScheduledTimeAsc(planId);
        return followupRepo.findAll();
    }

    public List<FollowupTask> listPatientFollowups(Long patientId) {
        return followupRepo.findByPatientIdOrderByScheduledTimeAsc(patientId);
    }

    /** 患者提交随访反馈 → 异常检测 → 更新任务状态 */
    @Transactional
    public FollowupTask submitFollowupFeedback(Long taskId, String feedback) {
        FollowupTask task = followupRepo.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("随访任务不存在: " + taskId));
        task.setPatientResponse(feedback);
        task.setExecutedAt(LocalDateTime.now());

        // 异常检测：优先调 FastAPI，失败降级为本地关键词
        boolean abnormal = false;
        String matched = "";
        try {
            Map<String, Object> r = callAbnormalCheck(feedback);
            abnormal = Boolean.TRUE.equals(r.get("is_abnormal"));
            @SuppressWarnings("unchecked")
            List<String> kws = (List<String>) r.get("matched_keywords");
            if (kws != null) matched = String.join(",", kws);
        } catch (Exception e) {
            // 降级：本地关键词
            log.warn("AI 异常检测失败，降级本地关键词: {}", e.getMessage());
            abnormal = checkLocalAbnormal(feedback);
        }
        task.setIsAbnormal(abnormal);
        task.setAbnormalKeywords(matched);
        task.setStatus("EXECUTED");

        if (abnormal) {
            log.warn("⚠ 随访异常预警: taskId={}, patientId={}, keywords={}", taskId, task.getPatientId(), matched);
        }
        return followupRepo.save(task);
    }

    /** 获取所有异常预警 */
    public List<FollowupTask> getAbnormalFollowups() {
        return followupRepo.findAll().stream()
                .filter(t -> Boolean.TRUE.equals(t.getIsAbnormal()))
                .sorted((a, b) -> b.getExecutedAt().compareTo(a.getExecutedAt()))
                .collect(java.util.stream.Collectors.toList());
    }

    public long countAbnormal() {
        return followupRepo.countByIsAbnormalTrue();
    }

    // —— 内部：FastAPI 调用 ——

    private Map<String, Object> callAI(Long patientId, String dischargeDiagnosis, String summary) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("patientName", "");
            body.put("dischargeDiagnosis", dischargeDiagnosis);
            body.put("dischargeInstructions", summary != null ? summary : "");
            body.put("surgeryInfo", "");

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.postForObject(
                    aiServiceUrl + "/api/ai/rehab-plan/generate", entity, Map.class);
            if (resp != null && "success".equals(resp.get("status"))) {
                return resp;
            }
        } catch (Exception e) {
            log.warn("FastAPI 康复计划调用失败: {}，降级为本地兜底模板", e.getMessage());
        }
        // 降级：用 medical_record 里的兜底模板逻辑
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("mode", "fallback");
        Map<String, Object> result = new HashMap<>();
        result.put("medicationPlan", "遵出院医嘱继续服药，注意观察病情变化");
        result.put("revisitDate", "出院后 7-14 天");
        result.put("revisitDept", "原住院科室");
        result.put("dietAdvice", "清淡易消化饮食，多吃蔬菜水果，戒烟限酒");
        result.put("exerciseAdvice", "出院后 1-3 天以休息为主，逐步过渡到轻度活动");
        result.put("precautions", "注意观察病情变化，有异常及时就医");
        fallback.put("result", result);
        return fallback;
    }

    private Map<String, Object> callAbnormalCheck(String feedback) {
        Map<String, Object> body = new HashMap<>();
        body.put("response", feedback);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        @SuppressWarnings("unchecked")
        Map<String, Object> resp = restTemplate.postForObject(
                aiServiceUrl + "/api/ai/followup/abnormal-check", entity, Map.class);
        return resp != null ? resp : new HashMap<>();
    }

    private boolean checkLocalAbnormal(String text) {
        if (text == null) return false;
        String[] kws = {"发热", "发烧", "疼痛", "红肿", "化脓", "出血", "血压高", "胸闷", "胸痛",
                "气短", "恶心", "呕吐", "呼吸困难", "晕倒", "意识模糊", "伤口裂开"};
        for (String kw : kws) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    // —— 随访消息构建（本地，不依赖 AI 也能跑） ——

    private String buildFollowupMessage(int days, String dept, String date) {
        if (days == 3) return "出院后第3天随访：请反馈体温、伤口、用药情况，如有不适请及时复诊。";
        if (days == 7) return "出院后第7天随访：请反馈当前主要症状、用药执行情况，是否有新的不适。";
        if (days == 14) return "出院后第14天复诊提醒：建议到【" + (dept != null ? dept : "原住院科室") + "】复诊，请反馈近一周身体状况。";
        return "出院后第30天随访：请反馈整体康复状况，药物是否用完，是否需要调整。";
    }

    // —— 数据修复入口（便于手动触发随访任务创建） ——

    /** 为所有已出院但还没有康复计划的患者补生成 */
    @Transactional
    public int backfillRehabPlans() {
        List<InpatientAdmission> discharged = admissionRepo.findByStatusInOrderByAdmissionTimeDesc(
                java.util.Collections.singletonList(AdmissionStatus.DISCHARGED));
        int count = 0;
        for (InpatientAdmission admission : discharged) {
            if (!rehabRepo.findByAdmissionId(admission.getId()).isPresent()) {
                try {
                    generateRehabPlan(admission.getId());
                    count++;
                } catch (Exception e) {
                    log.warn("补生成康复计划失败 admissionId={}: {}", admission.getId(), e.getMessage());
                }
            }
        }
        log.info("康复计划补生成完成: {}", count);
        return count;
    }
}
