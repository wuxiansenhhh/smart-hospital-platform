package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.enums.ExamType;
import com.hospital.dto.ExamCreateRequest;
import com.hospital.dto.ExamReportRequest;
import com.hospital.service.ExamService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 检查/检验接口：开单 / 报告 / 查询。
 */
@Tag(name = "检查检验", description = "LIS/PACS/ECG 申请与报告")
@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;

    /** 开单（医生）。 */
    @PostMapping
    public ApiResponse<ExamRequest> create(@Valid @RequestBody ExamCreateRequest req) {
        return ApiResponse.ok(examService.create(req));
    }

    /** 待执行列表（医技），可按类型过滤。 */
    @GetMapping("/pending")
    public ApiResponse<List<ExamRequest>> pending(
            @RequestParam(required = false) String type) {
        ExamType examType = null;
        if (type != null && !type.isEmpty()) {
            examType = ExamType.valueOf(type);
        }
        return ApiResponse.ok(examService.listPending(examType));
    }

    @GetMapping("/{id}")
    public ApiResponse<ExamRequest> get(@PathVariable Long id) {
        return ApiResponse.ok(examService.get(id));
    }

    @GetMapping("/visit/{visitId}")
    public ApiResponse<List<ExamRequest>> listByVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(examService.listByVisit(visitId));
    }

    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<ExamRequest>> listByPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(examService.listByPatient(patientId));
    }

    /** 提交报告（医技技师）。 */
    @PostMapping("/{id}/report")
    public ApiResponse<ExamRequest> report(@PathVariable Long id,
                                           @Valid @RequestBody ExamReportRequest req,
                                           @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(examService.report(id, req, userId));
    }
}
