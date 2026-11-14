package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.HospitalAlert;
import com.hospital.service.AlertService;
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
 * 医院统一告警中心：告警列表 + 闭环处理（确认/处理完成/关闭）。
 */
@Tag(name = "医院统一告警中心", description = "全院告警聚合与闭环处理")
@RestController
@RequestMapping("/api/hospital/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @GetMapping
    public ApiResponse<List<HospitalAlert>> list() {
        return ApiResponse.ok(alertService.list());
    }

    @GetMapping("/count")
    public ApiResponse<Map<String, Long>> count() {
        long pending = alertService.countPending();
        Map<String, Long> m = new java.util.HashMap<>();
        m.put("pending", pending);
        return ApiResponse.ok(m);
    }

    /** 确认告警（待处理 → 处理中） */
    @PostMapping("/{id}/acknowledge")
    public ApiResponse<HospitalAlert> acknowledge(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String handler = body == null ? null : body.get("handler");
        return ApiResponse.ok(alertService.acknowledge(id, handler));
    }

    /** 处理完成（处理中 → 已处理） */
    @PostMapping("/{id}/resolve")
    public ApiResponse<HospitalAlert> resolve(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String note = body == null ? null : body.get("note");
        return ApiResponse.ok(alertService.resolve(id, note));
    }

    /** 关闭告警（已处理 → 已关闭） */
    @PostMapping("/{id}/close")
    public ApiResponse<HospitalAlert> close(@PathVariable Long id) {
        return ApiResponse.ok(alertService.close(id));
    }
}
