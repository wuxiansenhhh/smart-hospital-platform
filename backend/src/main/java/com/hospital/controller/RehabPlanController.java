package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.FollowupTask;
import com.hospital.domain.RehabPlan;
import com.hospital.service.RehabPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * AI 康复计划 + 随访管理接口。
 */
@RestController
@RequestMapping("/api/rehab")
@RequiredArgsConstructor
public class RehabPlanController {

    private final RehabPlanService rehabService;

    /** 为出院患者生成 AI 康复计划（自动创建 3/7/14/30 天随访任务） */
    @PostMapping("/generate")
    public ApiResponse<RehabPlan> generate(@RequestParam Long admissionId) {
        return ApiResponse.ok(rehabService.generateRehabPlan(admissionId));
    }

    /** 重新生成（覆盖旧计划和随访任务） */
    @PostMapping("/regenerate")
    public ApiResponse<RehabPlan> regenerate(@RequestParam Long admissionId) {
        return ApiResponse.ok(rehabService.regenerateRehabPlan(admissionId));
    }

    /** 列出所有康复计划（可选 patientId 过滤） */
    @GetMapping("/plans")
    public ApiResponse<List<RehabPlan>> listPlans(@RequestParam(required = false) Long patientId) {
        return ApiResponse.ok(rehabService.listRehabPlans(patientId));
    }

    /** 单个康复计划详情 */
    @GetMapping("/plans/{id}")
    public ApiResponse<RehabPlan> getPlan(@PathVariable Long id) {
        return ApiResponse.ok(rehabService.getRehabPlan(id));
    }

    /** 某康复计划的所有随访任务 */
    @GetMapping("/plans/{id}/followups")
    public ApiResponse<List<FollowupTask>> listPlanFollowups(@PathVariable Long id) {
        return ApiResponse.ok(rehabService.listFollowupTasks(id));
    }

    /** 患者的所有随访任务 */
    @GetMapping("/followups")
    public ApiResponse<List<FollowupTask>> listFollowups(@RequestParam(required = false) Long patientId) {
        if (patientId != null) return ApiResponse.ok(rehabService.listPatientFollowups(patientId));
        return ApiResponse.ok(rehabService.listFollowupTasks(null));
    }

    /** 患者提交随访反馈（含异常检测） */
    @PostMapping("/followups/{id}/feedback")
    public ApiResponse<FollowupTask> submitFeedback(@PathVariable Long id,
                                                    @RequestBody Map<String, String> body) {
        String feedback = body.get("feedback");
        return ApiResponse.ok(rehabService.submitFollowupFeedback(id, feedback));
    }

    /** 获取所有异常预警 */
    @GetMapping("/alerts")
    public ApiResponse<List<FollowupTask>> listAlerts() {
        return ApiResponse.ok(rehabService.getAbnormalFollowups());
    }

    /** 异常预警计数（给驾驶舱用） */
    @GetMapping("/alerts/count")
    public ApiResponse<Map<String, Long>> countAlerts() {
        Map<String, Long> m = new java.util.HashMap<>();
        m.put("abnormalCount", rehabService.countAbnormal());
        return ApiResponse.ok(m);
    }

    /** 数据补生成：为所有已出院患者补生成康复计划 */
    @PostMapping("/backfill")
    public ApiResponse<Map<String, Object>> backfill() {
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("generated", rehabService.backfillRehabPlans());
        return ApiResponse.ok(m);
    }
}
