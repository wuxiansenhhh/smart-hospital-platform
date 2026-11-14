package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.ConsultSession;
import com.hospital.domain.Drug;
import com.hospital.domain.Prescription;
import com.hospital.domain.PrescriptionTemplate;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.service.InternetHospitalService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * 互联网医院控制器：在线复诊 + 处方模板 + 电子处方流转。
 */
@Tag(name = "互联网医院", description = "在线复诊 / 处方模板 / 电子处方流转")
@RestController
@RequestMapping("/api/internet-hospital")
@RequiredArgsConstructor
public class InternetHospitalController {

    private final InternetHospitalService ihService;

    // ========== 线上问诊 ==========

    @PostMapping("/consult-sessions")
    public ApiResponse<ConsultSession> createSession(@RequestBody CreateSessionReq req) {
        return ApiResponse.ok(ihService.createSession(req.patientId, req.doctorId, req.chiefComplaint, req.symptoms));
    }

    @PostMapping("/consult-sessions/{id}/complete")
    public ApiResponse<ConsultSession> completeSession(@PathVariable Long id,
                                                       @RequestBody CompleteSessionReq req) {
        return ApiResponse.ok(ihService.completeSession(id, req.diagnosis, req.treatmentPlan, req.prescriptionId));
    }

    @GetMapping("/consult-sessions/mine")
    public ApiResponse<List<ConsultSession>> myPending(
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(ihService.listMySessions(userId));
    }

    @GetMapping("/consult-sessions")
    public ApiResponse<List<ConsultSession>> allSessions() {
        return ApiResponse.ok(ihService.listAllSessions());
    }

    // ========== 处方模板 ==========

    @GetMapping("/prescription-templates")
    public ApiResponse<List<PrescriptionTemplate>> listTemplates(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(ihService.listTemplates(category, keyword));
    }

    @PostMapping("/prescription-templates")
    public ApiResponse<PrescriptionTemplate> saveTemplate(@RequestBody PrescriptionTemplate t) {
        return ApiResponse.ok(ihService.createTemplate(t));
    }

    @PostMapping("/prescription-templates/{id}/apply/{prescriptionId}")
    public ApiResponse<String> applyTemplate(@PathVariable Long id, @PathVariable Long prescriptionId) {
        ihService.applyTemplate(id, prescriptionId);
        return ApiResponse.ok("OK");
    }

    // ========== 电子处方流转 ==========

    @PostMapping("/prescriptions/{id}/submit")
    public ApiResponse<Prescription> submit(@PathVariable Long id) {
        return ApiResponse.ok(ihService.submit(id));
    }

    @PostMapping("/prescriptions/{id}/paid")
    public ApiResponse<Prescription> markPaid(@PathVariable Long id) {
        return ApiResponse.ok(ihService.markPaid(id));
    }

    @PostMapping("/prescriptions/{id}/review")
    public ApiResponse<Prescription> review(@PathVariable Long id, @RequestBody ReviewReq req) {
        return ApiResponse.ok(ihService.review(id, req.reviewer, req.notes));
    }

    @PostMapping("/prescriptions/{id}/start-dispensing")
    public ApiResponse<Prescription> startDispensing(@PathVariable Long id) {
        return ApiResponse.ok(ihService.startDispensing(id));
    }

    @PostMapping("/prescriptions/{id}/dispense")
    public ApiResponse<Prescription> dispense(@PathVariable Long id) {
        return ApiResponse.ok(ihService.dispense(id));
    }

    @GetMapping("/prescriptions/flow")
    public ApiResponse<List<Prescription>> flow(@RequestParam(required = false) String stage) {
        List<PrescriptionStatus> statuses;
        if (stage == null || stage.isEmpty() || "all".equalsIgnoreCase(stage)) {
            statuses = Arrays.asList(PrescriptionStatus.values());
        } else {
            statuses = Arrays.asList(PrescriptionStatus.valueOf(stage.toUpperCase()));
        }
        return ApiResponse.ok(ihService.listByStatuses(statuses));
    }

    // ========== AI 辅助开方 ==========

    @GetMapping("/ai/recommend")
    public ApiResponse<List<Drug>> recommend(@RequestParam String diagnosis) {
        return ApiResponse.ok(ihService.recommendDrugs(diagnosis));
    }

    // ========== 请求体 ==========

    @Data
    public static class CreateSessionReq {
        public Long patientId;
        public Long doctorId;
        public String chiefComplaint;
        public String symptoms;
    }

    @Data
    public static class CompleteSessionReq {
        public String diagnosis;
        public String treatmentPlan;
        public Long prescriptionId;
    }

    @Data
    public static class ReviewReq {
        public String reviewer;
        public String notes;
    }
}
