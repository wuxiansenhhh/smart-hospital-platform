package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.service.HospitalOverviewService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 医院级统一运营聚合接口（Hospital IOC 数据源）。
 */
@Tag(name = "医院运营中心", description = "健康度画像 + 资源压力 + 核心运营指标")
@RestController
@RequestMapping("/api/hospital")
@RequiredArgsConstructor
public class HospitalOverviewController {

    private final HospitalOverviewService overviewService;

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview() {
        return ApiResponse.ok(overviewService.overview());
    }
}
