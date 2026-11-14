package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.User;
import com.hospital.domain.enums.PrescriptionStatus;
import com.hospital.dto.PrescriptionCreateRequest;
import com.hospital.domain.Prescription;
import com.hospital.repository.UserRepository;
import com.hospital.service.PrescriptionService;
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
import java.util.Map;

/**
 * 处方接口：开方 / 发药 / 作废 / 查询。
 */
@Tag(name = "处方管理", description = "电子处方开具、药房发药")
@RestController
@RequestMapping("/api/prescriptions")
@RequiredArgsConstructor
public class PrescriptionController {

    private final PrescriptionService prescriptionService;
    private final UserRepository userRepository;

    /** 开方（医生）。 */
    @PostMapping
    public ApiResponse<Prescription> create(@Valid @RequestBody PrescriptionCreateRequest req,
                                            @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        Long doctorId = userRepository.findById(userId)
                .map(User::getDoctorId)
                .orElse(userId);
        return ApiResponse.ok(prescriptionService.create(req, doctorId));
    }

    /** 药房待发药列表。 */
    @GetMapping("/pending")
    public ApiResponse<List<Prescription>> pending() {
        return ApiResponse.ok(prescriptionService.listPending());
    }

    @GetMapping("/{id}")
    public ApiResponse<Prescription> get(@PathVariable Long id) {
        return ApiResponse.ok(prescriptionService.get(id));
    }

    @GetMapping("/visit/{visitId}")
    public ApiResponse<List<Prescription>> listByVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(prescriptionService.listByVisit(visitId));
    }

    @GetMapping
    public ApiResponse<List<Prescription>> listByPatient(@RequestParam Long patientId) {
        return ApiResponse.ok(prescriptionService.listByPatient(patientId));
    }

    /** 发药（药师）。 */
    @PostMapping("/{id}/dispense")
    public ApiResponse<Prescription> dispense(@PathVariable Long id) {
        return ApiResponse.ok(prescriptionService.dispense(id));
    }

    /** 作废处方（回补库存）。 */
    @PostMapping("/{id}/cancel")
    public ApiResponse<Prescription> cancel(@PathVariable Long id) {
        return ApiResponse.ok(prescriptionService.cancel(id));
    }

    /** 批量发药（药房勾选多张）。 */
    @PostMapping("/dispense-batch")
    public ApiResponse<Map<String, Integer>> dispenseBatch(@RequestBody Map<String, List<Long>> body) {
        List<Long> ids = body.get("ids");
        int ok = 0;
        for (Long id : ids) {
            prescriptionService.dispense(id);
            ok++;
        }
        return ApiResponse.ok(java.util.Collections.singletonMap("dispensed", ok));
    }
}
