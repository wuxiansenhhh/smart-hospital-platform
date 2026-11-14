package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.ApacheScore;
import com.hospital.domain.PatientVital;
import com.hospital.service.IcuService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ICU 重症监护：生命体征录入 / APACHE II / SOFA / qSOFA 评分 / 脓毒症预警。
 */
@Tag(name = "ICU重症监护", description = "生命体征与ICU评分")
@RestController
@RequestMapping("/api/icu")
@RequiredArgsConstructor
public class IcuController {

    private final IcuService icuService;

    // ---------- 生命体征 ----------

    @PostMapping("/vitals")
    public ApiResponse<PatientVital> saveVital(@RequestBody PatientVital vital,
                                               @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        vital.setRecordedBy(userId);
        return ApiResponse.ok(icuService.saveVital(vital));
    }

    @GetMapping("/vitals/patient/{patientId}")
    public ApiResponse<List<PatientVital>> listVitals(@PathVariable Long patientId) {
        return ApiResponse.ok(icuService.listVitals(patientId));
    }

    @GetMapping("/vitals/patient/{patientId}/latest")
    public ApiResponse<PatientVital> latestVital(@PathVariable Long patientId) {
        return ApiResponse.ok(icuService.latestVital(patientId));
    }

    // ---------- 评分 ----------

    /** 自动根据最新生命体征计算 APACHE II / qSOFA / SOFA 并保存。 */
    @PostMapping("/score/patient/{patientId}/auto")
    public ApiResponse<ApacheScore> autoScore(@PathVariable Long patientId) {
        return ApiResponse.ok(icuService.autoScore(patientId));
    }

    /** 手动录入/覆盖评分。 */
    @PostMapping("/score")
    public ApiResponse<ApacheScore> saveScore(@RequestBody ApacheScore score) {
        return ApiResponse.ok(icuService.saveScore(score));
    }

    @GetMapping("/score/patient/{patientId}")
    public ApiResponse<List<ApacheScore>> listScores(@PathVariable Long patientId) {
        return ApiResponse.ok(icuService.listScores(patientId));
    }
}
