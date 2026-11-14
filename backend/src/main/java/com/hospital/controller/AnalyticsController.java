package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.dto.AnalyticsVO;
import com.hospital.service.AnalyticsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运营决策分析接口（ADMIN）：14 天趋势 / 科室运营 / 简化 DRG。
 */
@Tag(name = "运营分析", description = "趋势/科室运营/DRG 简化分组")
@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/overview")
    public ApiResponse<AnalyticsVO> overview() {
        return ApiResponse.ok(analyticsService.overview());
    }
}
