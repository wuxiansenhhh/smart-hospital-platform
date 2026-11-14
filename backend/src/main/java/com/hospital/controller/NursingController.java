package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.NursingRecord;
import com.hospital.dto.NursingRecordRequest;
import com.hospital.service.NursingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 住院护理记录接口：录入与查询。
 */
@Tag(name = "住院护理", description = "生命体征/护理记录")
@RestController
@RequestMapping("/api/nursing")
@RequiredArgsConstructor
public class NursingController {

    private final NursingService nursingService;

    /** 录入护理记录（护士）。 */
    @PostMapping
    public ApiResponse<NursingRecord> create(@Valid @RequestBody NursingRecordRequest req,
                                             @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(nursingService.create(req, userId));
    }

    /** 某次住院的护理记录。 */
    @GetMapping("/admission/{admissionId}")
    public ApiResponse<List<NursingRecord>> byAdmission(@PathVariable Long admissionId) {
        return ApiResponse.ok(nursingService.listByAdmission(admissionId));
    }

    /** 患者全部护理记录。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<NursingRecord>> byPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(nursingService.listByPatient(patientId));
    }
}
