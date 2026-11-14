package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.dto.PatientCreateRequest;
import com.hospital.dto.PatientVO;
import com.hospital.service.PatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 患者接口：建档（身份证号幂等）、搜索与查询。
 */
@Tag(name = "患者", description = "患者建档、搜索与查询")
@RestController
@RequestMapping("/api/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService patientService;

    /** 列出全部患者（最多 50 条，按 ID 倒序）。供 ICU/病区等页面下拉使用。 */
    @GetMapping
    public ApiResponse<List<PatientVO>> list() {
        return ApiResponse.ok(patientService.search(null));
    }

    @PostMapping
    public ApiResponse<PatientVO> createOrGet(@Valid @RequestBody PatientCreateRequest req) {
        return ApiResponse.ok(patientService.createOrGet(req));
    }

    /** 按姓名/身份证号模糊搜索。 */
    @GetMapping("/search")
    public ApiResponse<List<PatientVO>> search(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(patientService.search(keyword));
    }

    @GetMapping("/{id}")
    public ApiResponse<PatientVO> get(@PathVariable Long id) {
        return ApiResponse.ok(patientService.get(id));
    }
}
