package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.InpatientAdmission;
import com.hospital.dto.AdmitRequest;
import com.hospital.dto.DischargeRequest;
import com.hospital.service.InpatientService;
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
 * 住院管理接口：入院登记 / 转床 / 出院 / 在院列表。
 */
@Tag(name = "住院管理", description = "入院/床位/出院")
@RestController
@RequestMapping("/api/inpatient")
@RequiredArgsConstructor
public class InpatientController {

    private final InpatientService inpatientService;

    /** 入院登记。 */
    @PostMapping("/admit")
    public ApiResponse<InpatientAdmission> admit(@Valid @RequestBody AdmitRequest req,
                                                  @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long operatorId) {
        return ApiResponse.ok(inpatientService.admit(req, operatorId));
    }

    /** 转床。 */
    @PostMapping("/{id}/transfer")
    public ApiResponse<InpatientAdmission> transferBed(@PathVariable Long id,
                                                       @RequestParam Long bedId) {
        return ApiResponse.ok(inpatientService.transferBed(id, bedId));
    }

    /** 出院办理。 */
    @PostMapping("/{id}/discharge")
    public ApiResponse<InpatientAdmission> discharge(@PathVariable Long id,
                                                     @Valid @RequestBody DischargeRequest req) {
        return ApiResponse.ok(inpatientService.discharge(id, req));
    }

    @GetMapping("/{id}")
    public ApiResponse<InpatientAdmission> get(@PathVariable Long id) {
        return ApiResponse.ok(inpatientService.get(id));
    }

    /** 在院患者列表。 */
    @GetMapping("/in-hospital")
    public ApiResponse<List<InpatientAdmission>> inHospital() {
        return ApiResponse.ok(inpatientService.listInHospital());
    }

    /** 患者住院记录。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<InpatientAdmission>> byPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(inpatientService.listByPatient(patientId));
    }
}
