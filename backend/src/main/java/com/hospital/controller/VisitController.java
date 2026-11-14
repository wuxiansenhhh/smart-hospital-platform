package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.Visit;
import com.hospital.service.VisitService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 就诊接口：接诊（开始就诊）/ 结束就诊 / 查询。
 */
@Tag(name = "就诊管理", description = "接诊、结束就诊、就诊记录查询")
@RestController
@RequestMapping("/api/visits")
@RequiredArgsConstructor
public class VisitController {

    private final VisitService visitService;

    /** 接诊：由预约创建就诊记录。 */
    @PostMapping("/start")
    public ApiResponse<Visit> start(@RequestBody Map<String, Long> body) {
        Long appointmentId = body.get("appointmentId");
        return ApiResponse.ok(visitService.start(appointmentId));
    }

    /** 结束就诊。 */
    @PostMapping("/{id}/complete")
    public ApiResponse<Visit> complete(@PathVariable Long id) {
        return ApiResponse.ok(visitService.complete(id));
    }

    @GetMapping("/{id}")
    public ApiResponse<Visit> get(@PathVariable Long id) {
        return ApiResponse.ok(visitService.get(id));
    }

    /** 患者就诊记录列表（患者360时间线用）。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<Visit>> listByPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(visitService.listByPatient(patientId));
    }
}
