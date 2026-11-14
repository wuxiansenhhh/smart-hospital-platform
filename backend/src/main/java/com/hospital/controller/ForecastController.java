package com.hospital.controller;

import com.hospital.service.ForecastService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 预测分析控制器：门诊量 / 床位占用 / 药品需求时间序列预测。
 *
 * <p>后端合成历史数据 → 调用 FastAPI AI 服务（ARIMA+ETS 集成）→ 返回 history + forecast。</p>
 */
@RestController
@RequestMapping("/api/forecast")
@RequiredArgsConstructor
public class ForecastController {

    private final ForecastService forecastService;

    /**
     * 门诊量预测：未来 7 天（默认）。
     * 历史数据：近 90 天合成。
     */
    @GetMapping("/outpatient")
    public ResponseEntity<Map<String, Object>> outpatient(
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(forecastService.outpatient(days));
    }

    /**
     * 床位占用预测：未来 3 天。
     */
    @GetMapping("/bed")
    public ResponseEntity<Map<String, Object>> bed() {
        return ResponseEntity.ok(forecastService.bed());
    }

    /**
     * 药品需求预测：未来 7 天。
     */
    @GetMapping("/drug/{drugId}")
    public ResponseEntity<Map<String, Object>> drug(
            @PathVariable Long drugId,
            @RequestParam(required = false) String drugName) {
        return ResponseEntity.ok(forecastService.drug(drugId, drugName));
    }

    /**
     * 快捷入口：一次返回门诊 + 床位预测（数据驾驶舱用）。
     */
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview() {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("outpatient", forecastService.outpatient(7));
        result.put("bed", forecastService.bed());
        return ResponseEntity.ok(result);
    }
}
