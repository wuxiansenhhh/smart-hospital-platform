package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.dto.DashboardStatsVO;
import com.hospital.service.DashboardService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据驾驶舱接口。
 */
@Tag(name = "运营驾驶舱", description = "实时运营统计")
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public ApiResponse<DashboardStatsVO> stats() {
        return ApiResponse.ok(dashboardService.stats());
    }
}
