package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.LabCriticalConfig;
import com.hospital.domain.LabResult;
import com.hospital.domain.LabSpecimen;
import com.hospital.service.LabService;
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

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * LIS 检验增强接口：标本管理、危急值、结果、质控。
 */
@Tag(name = "LIS检验", description = "标本/危急值/结果/质控")
@RestController
@RequestMapping("/api/lab")
@RequiredArgsConstructor
public class LabController {

    private final LabService labService;

    // ========== 标本管理 ==========

    @PostMapping("/specimen")
    public ApiResponse<LabSpecimen> collect(@Valid @RequestBody CollectReq req) {
        return ApiResponse.ok(labService.collect(
                req.requestId, req.specimenType, req.collectionPerson));
    }

    @GetMapping("/specimen")
    public ApiResponse<List<LabSpecimen>> listSpecimens(
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(labService.listSpecimens(status));
    }

    @GetMapping("/specimen/{id}")
    public ApiResponse<LabSpecimen> getSpecimen(@PathVariable Long id) {
        return ApiResponse.ok(labService.getSpecimen(id));
    }

    @PutMapping("/specimen/{id}/receive")
    public ApiResponse<LabSpecimen> receive(@PathVariable Long id,
                                            @RequestParam(required = false) String person) {
        return ApiResponse.ok(labService.receive(id, person));
    }

    @PutMapping("/specimen/{id}/reject")
    public ApiResponse<LabSpecimen> reject(@PathVariable Long id,
                                           @RequestParam String reason) {
        return ApiResponse.ok(labService.reject(id, reason));
    }

    // ========== 结果 ==========

    /** 模拟仪器生成（根据申请单 itemName 推断项目） */
    @PostMapping("/result/generate")
    public ApiResponse<List<LabResult>> generateResults(@RequestParam Long requestId) {
        return ApiResponse.ok(labService.generateResults(requestId));
    }

    /** 手工录入单条结果 */
    @PostMapping("/result")
    public ApiResponse<LabResult> manualInput(@RequestBody ManualReq req) {
        return ApiResponse.ok(labService.manualInput(
                req.requestId, req.testItem, req.resultValue,
                req.unit, req.referenceRange, req.specimenId));
    }

    @GetMapping("/result/request/{requestId}")
    public ApiResponse<List<LabResult>> listResults(@PathVariable Long requestId) {
        return ApiResponse.ok(labService.listResultsByRequest(requestId));
    }

    @PutMapping("/result/{id}/review")
    public ApiResponse<LabResult> review(@PathVariable Long id,
                                         @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long uid) {
        return ApiResponse.ok(labService.reviewResult(id, uid));
    }

    /** 发布整申请单的所有结果 */
    @PutMapping("/result/release/{requestId}")
    public ApiResponse<ExamRequest> release(@PathVariable Long requestId,
                                            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long uid) {
        return ApiResponse.ok(labService.releaseRequest(requestId, uid));
    }

    // ========== 危急值 ==========

    @GetMapping("/result/check-critical/{requestId}")
    public ApiResponse<List<LabResult>> checkCritical(@PathVariable Long requestId) {
        return ApiResponse.ok(labService.checkCritical(requestId));
    }

    @GetMapping("/result/critical")
    public ApiResponse<List<LabResult>> listUnsentCritical() {
        return ApiResponse.ok(labService.listUnsentCritical());
    }

    @PostMapping("/result/critical/{id}/notify")
    public ApiResponse<Map<String, Object>> notifyCritical(@PathVariable Long id) {
        return ApiResponse.ok(labService.notifyCritical(id));
    }

    // ========== 危急值配置 ==========

    @GetMapping("/critical-config")
    public ApiResponse<List<LabCriticalConfig>> listConfigs() {
        return ApiResponse.ok(labService.listCriticalConfigs());
    }

    // ========== 质控数据 ==========

    @GetMapping("/quality-control")
    public ApiResponse<Map<String, Object>> getQc(
            @RequestParam(required = false) String testItem) {
        return ApiResponse.ok(labService.getQualityControl(testItem));
    }

    // ========== DTO ==========

    @Data
    public static class CollectReq {
        @NotNull Long requestId;
        @NotBlank String specimenType;
        String collectionPerson;
    }

    @Data
    public static class ManualReq {
        @NotNull Long requestId;
        Long specimenId;
        @NotBlank String testItem;
        @NotBlank String resultValue;
        String unit;
        String referenceRange;
    }
}
