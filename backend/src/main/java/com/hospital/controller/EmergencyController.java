package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.InpatientAdmission;
import com.hospital.dto.EmergencyVisitCompleteRequest;
import com.hospital.dto.EmergencyVisitRequest;
import com.hospital.dto.ObservationAdmitRequest;
import com.hospital.dto.TriageRequest;
import com.hospital.service.EmergencyBedService;
import com.hospital.service.EmergencyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/**
 * 急诊管理接口：预检分诊（自动分级） + 急诊就诊（接诊/病历/转归） + 床位关联入观。
 */
@Tag(name = "急诊管理", description = "分诊/就诊/转归/入观")
@RestController
@RequestMapping("/api/emergency")
@RequiredArgsConstructor
public class EmergencyController {

    private final EmergencyService emergencyService;
    private final EmergencyBedService emergencyBedService;

    /** 急诊分诊（自动计算分诊级别与绿色通道）。 */
    @PostMapping("/triage")
    public ApiResponse<EmergencyTriage> triage(@Valid @RequestBody TriageRequest req,
                                                @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(emergencyService.triage(req, userId));
    }

    /** 床位关联入观：锁顺序 EmergencyVisit → EmergencyBed。 */
    @PostMapping("/beds/{sceneBedId}/observations")
    public ApiResponse<EmergencyObservation> admitObservation(
            @PathVariable String sceneBedId,
            @Valid @RequestBody ObservationAdmitRequest req,
            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long operatorId) {
        return ApiResponse.ok(emergencyBedService.admitObservation(sceneBedId, req.getVisitId(),
                req.getObsDiagnosis(), req.getObsProgress(), operatorId));
    }

    /** 分诊记录列表。 */
    @GetMapping("/triage")
    public ApiResponse<List<EmergencyTriage>> listTriage() {
        return ApiResponse.ok(emergencyService.listTriage());
    }

    @GetMapping("/triage/{id}")
    public ApiResponse<EmergencyTriage> getTriage(@PathVariable Long id) {
        return ApiResponse.ok(emergencyService.getTriage(id));
    }

    /** 待接诊/抢救中/留观中 列表。 */
    @GetMapping("/active")
    public ApiResponse<List<EmergencyVisit>> listActive() {
        return ApiResponse.ok(emergencyService.listActive());
    }

    /** 今日急诊就诊列表。 */
    @GetMapping("/today")
    public ApiResponse<List<EmergencyVisit>> listToday() {
        return ApiResponse.ok(emergencyService.listToday());
    }

    @GetMapping("/visit/{id}")
    public ApiResponse<EmergencyVisit> getVisit(@PathVariable Long id) {
        return ApiResponse.ok(emergencyService.getVisit(id));
    }

    /** 医生接诊。 */
    @PostMapping("/visit/{id}/receive")
    public ApiResponse<EmergencyVisit> receive(@PathVariable Long id,
                                                @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(emergencyService.receive(id, userId));
    }

    /** 保存急诊病历。 */
    @PostMapping("/visit/emr")
    public ApiResponse<EmergencyVisit> saveEmr(@Valid @RequestBody EmergencyVisitRequest req) {
        return ApiResponse.ok(emergencyService.saveEmr(req));
    }

    /** 结束就诊（填写转归）。 */
    @PostMapping("/visit/complete")
    public ApiResponse<EmergencyVisit> complete(@Valid @RequestBody EmergencyVisitCompleteRequest req) {
        return ApiResponse.ok(emergencyService.complete(req));
    }

    /** 急诊一键转住院。 */
    @PostMapping("/transfer-to-inpatient")
    public ApiResponse<InpatientAdmission> transferToInpatient(
            @Valid @RequestBody TransferRequest req,
            @RequestAttribute(value = AuthInterceptor.ATTR_USER_ID, required = false) Long userId) {
        return ApiResponse.ok(emergencyService.transferToInpatient(
                req.getVisitId(), req.getDeptId(), req.getDoctorId(), req.getBedId(), userId));
    }

    @Data
    public static class TransferRequest {
        @NotNull
        private Long visitId;
        @NotNull
        private Long deptId;
        @NotNull
        private Long doctorId;
        @NotNull
        private Long bedId;
        private BigDecimal deposit;
    }
}
