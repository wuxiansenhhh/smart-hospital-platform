package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.Surgery;
import com.hospital.domain.SurgeryApply;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.dto.PreOpAssessmentRequest;
import com.hospital.dto.SurgeryApplyRequest;
import com.hospital.dto.SurgeryRecordRequest;
import com.hospital.dto.SurgeryScheduleRequest;
import com.hospital.service.SurgeryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 手术管理接口：手术申请/术前评估/排程/术中记录/术后复苏/取消/手术室。
 */
@Tag(name = "手术管理", description = "手术申请/排程/术中记录/术后复苏")
@RestController
@RequestMapping("/api/surgery")
@RequiredArgsConstructor
public class SurgeryController {

    private final SurgeryService surgeryService;

    /** 提交手术申请。 */
    @PostMapping("/apply")
    public ApiResponse<SurgeryApply> apply(@Valid @RequestBody SurgeryApplyRequest req,
                                           @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(surgeryService.apply(req, userId));
    }

    /** 麻醉术前访视/评估。 */
    @PostMapping("/preop-assess")
    public ApiResponse<SurgeryApply> preOpAssess(@Valid @RequestBody PreOpAssessmentRequest req) {
        return ApiResponse.ok(surgeryService.preOpAssess(req));
    }

    /** 手术排程。 */
    @PostMapping("/schedule")
    public ApiResponse<Surgery> schedule(@Valid @RequestBody SurgeryScheduleRequest req) {
        return ApiResponse.ok(surgeryService.schedule(req));
    }

    /** 手术开始（患者入室）。 */
    @PostMapping("/{id}/start")
    public ApiResponse<Surgery> start(@PathVariable Long id) {
        return ApiResponse.ok(surgeryService.start(id));
    }

    /** 保存术中/术后记录。 */
    @PostMapping("/record")
    public ApiResponse<Surgery> saveRecord(@Valid @RequestBody SurgeryRecordRequest req) {
        return ApiResponse.ok(surgeryService.saveRecord(req));
    }

    /** 手术完成（进入 PACU 复苏，手术室转消毒）。 */
    @PostMapping("/{id}/complete")
    public ApiResponse<Surgery> complete(@PathVariable Long id) {
        return ApiResponse.ok(surgeryService.complete(id));
    }

    /** 复苏完成送回病房。 */
    @PostMapping("/{id}/discharge-pacu")
    public ApiResponse<Surgery> dischargePacu(@PathVariable Long id) {
        return ApiResponse.ok(surgeryService.dischargePacu(id));
    }

    /** 取消手术申请。 */
    @PostMapping("/apply/{id}/cancel")
    public ApiResponse<SurgeryApply> cancel(@PathVariable Long id,
                                           @RequestParam(required = false) String reason) {
        return ApiResponse.ok(surgeryService.cancel(id, reason));
    }

    /** 手术申请列表。 */
    @GetMapping("/applies")
    public ApiResponse<List<SurgeryApply>> listApplies() {
        return ApiResponse.ok(surgeryService.listApplies());
    }

    /** 手术记录列表。 */
    @GetMapping("/list")
    public ApiResponse<List<Surgery>> listSurgeries() {
        return ApiResponse.ok(surgeryService.listSurgeries());
    }

    /** 按状态查手术。 */
    @GetMapping("/status/{status}")
    public ApiResponse<List<Surgery>> listByStatus(@PathVariable SurgeryStatus status) {
        return ApiResponse.ok(surgeryService.listByStatus(status));
    }

    /** 患者手术历史。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<Surgery>> listByPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(surgeryService.listByPatient(patientId));
    }

    /** 手术详情。 */
    @GetMapping("/{id}")
    public ApiResponse<Surgery> get(@PathVariable Long id) {
        return ApiResponse.ok(surgeryService.get(id));
    }

    // ---------- 手术室 ----------

    /** 手术室列表。 */
    @GetMapping("/rooms")
    public ApiResponse<List<OperatingRoom>> listRooms() {
        return ApiResponse.ok(surgeryService.listRooms());
    }

    /** 更新手术室状态（消毒完成/维护等）。 */
    @PostMapping("/rooms/{id}/status")
    public ApiResponse<OperatingRoom> updateRoomStatus(@PathVariable Long id,
                                                      @RequestParam RoomStatus status) {
        return ApiResponse.ok(surgeryService.updateRoomStatus(id, status));
    }

    // ---------- 手术安全核查（三方签字） ----------

    /**
     * 手术安全核查签字（主刀/麻醉/巡回护士三方）。
     * role 取值：SURGEON / ANESTHESIOLOGIST / NURSE
     */
    @PostMapping("/{id}/safety-check")
    public ApiResponse<Surgery> safetyCheck(@PathVariable Long id,
                                            @RequestBody SafetyCheckRequest req,
                                            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(surgeryService.safetyCheck(id, req.getRole(), userId));
    }

    /** 撤销某一方签字。 */
    @PostMapping("/{id}/safety-check/undo")
    public ApiResponse<Surgery> undoSafetyCheck(@PathVariable Long id,
                                                @RequestBody SafetyCheckRequest req) {
        return ApiResponse.ok(surgeryService.undoSafetyCheck(id, req.getRole()));
    }

    /** 三方核查请求 DTO。 */
    @lombok.Data
    public static class SafetyCheckRequest {
        /** SURGEON / ANESTHESIOLOGIST / NURSE */
        private String role;
    }
}
