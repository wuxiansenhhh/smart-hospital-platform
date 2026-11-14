package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.dto.EmrSaveRequest;
import com.hospital.dto.MedicalRecordVO;
import com.hospital.service.MedicalRecordService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 电子病历接口：保存（含AI质控）/ 查询。
 */
@Tag(name = "电子病历", description = "病历保存（AI质控）、按患者/就诊查询")
@RestController
@RequestMapping("/api/emr/records")
@RequiredArgsConstructor
public class MedicalRecordController {

    private final MedicalRecordService recordService;

    /** 保存病历，返回病历与 AI 质控结果。 */
    @PostMapping
    public ApiResponse<MedicalRecordVO> save(@Valid @RequestBody EmrSaveRequest req) {
        return ApiResponse.ok(recordService.save(req));
    }

    @GetMapping("/{id}")
    public ApiResponse<MedicalRecordVO> get(@PathVariable Long id) {
        return ApiResponse.ok(recordService.get(id));
    }

    /** 患者病历列表（患者360用）。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<MedicalRecordVO>> listByPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(recordService.listByPatient(patientId));
    }

    /** 某次就诊的病历。 */
    @GetMapping("/visit/{visitId}")
    public ApiResponse<List<MedicalRecordVO>> listByVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(recordService.listByVisit(visitId));
    }
}
