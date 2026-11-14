package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.PacsImage;
import com.hospital.service.PacsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * PACS 影像增强接口：影像上传/调阅/报告模板。
 */
@Tag(name = "PACS影像", description = "影像/模板/结构化报告")
@RestController
@RequestMapping("/api/pacs")
@RequiredArgsConstructor
public class PacsController {

    private final PacsService pacsService;

    // ========== 影像管理 ==========

    /** 为某个 PACS 申请生成伪影像（模拟仪器上传） */
    @PostMapping("/upload/{requestId}")
    public ApiResponse<List<PacsImage>> upload(
            @PathVariable Long requestId,
            @RequestParam(defaultValue = "4") int count) {
        return ApiResponse.ok(pacsService.uploadImages(requestId, count));
    }

    /** 列出申请单的所有影像 */
    @GetMapping("/images/{requestId}")
    public ApiResponse<List<PacsImage>> listImages(@PathVariable Long requestId) {
        return ApiResponse.ok(pacsService.listByRequest(requestId));
    }

    /** 列出待出报告的 PACS 申请 */
    @GetMapping("/unreported")
    public ApiResponse<List<ExamRequest>> listUnreported() {
        return ApiResponse.ok(pacsService.listUnreportedPacs());
    }

    // ========== 报告模板 ==========

    @GetMapping("/templates")
    public ApiResponse<List<Map<String, Object>>> templates() {
        return ApiResponse.ok(pacsService.getReportTemplates());
    }

    // ========== 结构化报告 ==========

    @PutMapping("/report/{requestId}")
    public ApiResponse<ExamRequest> saveReport(@PathVariable Long requestId,
                                               @RequestBody SaveReportReq req) {
        return ApiResponse.ok(pacsService.saveStructuredReport(
                requestId, req.findings, req.impression, req.techNote));
    }

    @Data
    public static class SaveReportReq {
        /** 影像所见 */
        private String findings;
        /** 印象/结论 */
        private String impression;
        /** 技术注释 */
        private String techNote;
    }
}
