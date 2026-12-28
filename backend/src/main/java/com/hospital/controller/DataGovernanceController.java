package com.hospital.controller;

import com.hospital.domain.DataQualityReport;
import com.hospital.domain.DataQualityRule;
import com.hospital.service.DataQualityService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 数据治理中心控制器。
 * 提供质量规则配置、扫描执行、报告查看与脱敏。
 */
@RestController
@RequestMapping("/api/data-governance")
public class DataGovernanceController {

    private final DataQualityService service;

    public DataGovernanceController(DataQualityService service) {
        this.service = service;
    }

    /** 规则列表 */
    @GetMapping("/rules")
    public List<DataQualityRule> listRules() {
        return service.listRules();
    }

    /** 新增/更新规则 */
    @PostMapping("/rules")
    public DataQualityRule saveRule(@RequestBody DataQualityRule rule) {
        return service.saveRule(rule);
    }

    /** 删除规则 */
    @DeleteMapping("/rules/{id}")
    public Map<String, Object> deleteRule(@PathVariable Long id) {
        service.deleteRule(id);
        return Map.of("deleted", true);
    }

    /** 执行扫描 */
    @PostMapping("/scan")
    public DataQualityReport runScan() {
        return service.runScan();
    }

    /** 历史报告 */
    @GetMapping("/reports")
    public List<DataQualityReport> listReports() {
        return service.listReports();
    }

    /** 字段脱敏示例 */
    @PostMapping("/mask")
    public Map<String, Object> mask(@RequestBody Map<String, String> req) {
        String column = req.getOrDefault("column", "");
        String value = req.getOrDefault("value", "");
        return Map.of("masked", service.maskValue(column, value));
    }
}
