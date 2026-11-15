package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.service.TwinService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 数字孪生运营数据接口：聚合 KPI/医生/检查室/床位/预警/趋势/排行，
 * 以及设备层、事件流、运营指标、患者空间位置（智慧医院 2.0）。
 */
@Tag(name = "数字孪生运营数据", description = "数字孪生实时运营数据聚合")
@RestController
@RequestMapping("/api/twin")
@RequiredArgsConstructor
public class TwinController {

    private final TwinService twinService;

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview() {
        return ApiResponse.ok(twinService.overview());
    }

    @GetMapping("/equipment")
    public ApiResponse<List<Map<String, Object>>> equipment() {
        return ApiResponse.ok(twinService.equipment());
    }

    @GetMapping("/events")
    public ApiResponse<List<Map<String, Object>>> events() {
        return ApiResponse.ok(twinService.events());
    }

    @GetMapping("/metrics")
    public ApiResponse<Map<String, Object>> metrics() {
        return ApiResponse.ok(twinService.metrics());
    }

    @GetMapping("/patients")
    public ApiResponse<List<Map<String, Object>>> patients() {
        return ApiResponse.ok(twinService.patients());
    }

    /** 急诊留观床位只读业务数据（供 1F 留观床位详情按 bedNo 精确匹配）。 */
    @GetMapping("/observation-beds")
    public ApiResponse<Map<String, Object>> observationBeds() {
        return ApiResponse.ok(twinService.observationBeds());
    }
}
