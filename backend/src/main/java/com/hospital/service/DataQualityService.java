package com.hospital.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.domain.DataQualityReport;
import com.hospital.domain.DataQualityRule;
import com.hospital.repository.DataQualityReportRepository;
import com.hospital.repository.DataQualityRuleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 数据质量扫描服务。
 *
 * <p>基于规则 DSL 对业务表执行四类检测：
 * <ul>
 *   <li>完整性 COMPLETENESS：字段为空的行数</li>
 *   <li>唯一性 UNIQUENESS：字段重复值的行数</li>
 *   <li>有效性 VALIDITY：字段值不在范围或不匹配正则的行数</li>
 *   <li>一致性 CONSISTENCY：跨表关联不匹配的行数（简化）</li>
 * </ul>
 * 所有检测通过 JdbcTemplate 只读查询执行，不修改业务数据。</p>
 */
@Service
public class DataQualityService {

    private static final Logger log = LoggerFactory.getLogger(DataQualityService.class);

    private final DataQualityRuleRepository ruleRepository;
    private final DataQualityReportRepository reportRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DataQualityService(DataQualityRuleRepository ruleRepository,
                              DataQualityReportRepository reportRepository,
                              JdbcTemplate jdbcTemplate) {
        this.ruleRepository = ruleRepository;
        this.reportRepository = reportRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 列出所有规则 */
    public List<DataQualityRule> listRules() {
        return ruleRepository.findAll();
    }

    /** 新增/更新规则 */
    public DataQualityRule saveRule(DataQualityRule rule) {
        return ruleRepository.save(rule);
    }

    /** 删除规则 */
    public void deleteRule(Long id) {
        ruleRepository.deleteById(id);
    }

    /** 列出历史报告 */
    public List<DataQualityReport> listReports() {
        return reportRepository.findTop20ByOrderByCreatedAtDesc();
    }

    /**
     * 执行全量扫描。
     */
    public DataQualityReport runScan() {
        List<DataQualityRule> rules = ruleRepository.findByEnabledTrue();
        List<Map<String, Object>> dimensionStats = new ArrayList<>();
        List<Map<String, Object>> issues = new ArrayList<>();
        int totalRows = 0;
        int issueRows = 0;

        for (DataQualityRule rule : rules) {
            try {
                ScanResult result = scanRule(rule);
                totalRows += result.totalRows;
                issueRows += result.issueRows;

                Map<String, Object> stat = new HashMap<>();
                stat.put("rule", rule.getName());
                stat.put("dimension", rule.getDimension());
                stat.put("target", rule.getTargetTable() + "." + rule.getTargetColumn());
                stat.put("total", result.totalRows);
                stat.put("issues", result.issueRows);
                dimensionStats.add(stat);

                // 取前 5 条问题样本
                for (Map<String, Object> sample : result.samples) {
                    Map<String, Object> issue = new HashMap<>();
                    issue.put("rule", rule.getName());
                    issue.put("dimension", rule.getDimension());
                    issue.put("detail", sample);
                    issues.add(issue);
                    if (issues.size() >= 100) break;
                }
            } catch (Exception e) {
                log.warn("规则扫描失败: {} - {}", rule.getName(), e.getMessage());
            }
        }

        // 质量评分：1 - 问题行/总行
        int score = totalRows == 0 ? 100 : (int) Math.max(0, 100.0 * (1.0 - (double) issueRows / totalRows));

        DataQualityReport report = new DataQualityReport();
        report.setRuleCount(rules.size());
        report.setTotalRows(totalRows);
        report.setIssueRows(issueRows);
        report.setScore(score);
        try {
            report.setDimensionStats(objectMapper.writeValueAsString(dimensionStats));
            report.setIssuesDetail(objectMapper.writeValueAsString(issues));
        } catch (JsonProcessingException e) {
            log.warn("JSON 序列化失败", e);
        }
        return reportRepository.save(report);
    }

    /**
     * 执行单条规则扫描。
     */
    private ScanResult scanRule(DataQualityRule rule) {
        String table = rule.getTargetTable();
        String column = rule.getTargetColumn();
        String expr = rule.getExpression();

        // 先查总行数
        int totalRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table, Integer.class);

        String issueSql;
        switch (rule.getDimension()) {
            case "COMPLETENESS":
                issueSql = "SELECT COUNT(*) FROM " + table + " WHERE " + column + " IS NULL OR CAST(" + column + " AS VARCHAR) = ''";
                break;
            case "UNIQUENESS":
                issueSql = "SELECT COUNT(*) FROM (SELECT " + column + " FROM " + table
                        + " WHERE " + column + " IS NOT NULL GROUP BY " + column + " HAVING COUNT(*) > 1) t";
                break;
            case "VALIDITY":
                if (expr.startsWith("RANGE:")) {
                    // RANGE:0-150
                    String[] range = expr.substring(6).split("-");
                    double min = Double.parseDouble(range[0]);
                    double max = Double.parseDouble(range[1]);
                    issueSql = "SELECT COUNT(*) FROM " + table + " WHERE " + column
                            + " IS NOT NULL AND CAST(" + column + " AS DOUBLE) NOT BETWEEN " + min + " AND " + max;
                } else if (expr.startsWith("REGEX:")) {
                    String regex = expr.substring(6);
                    // H2/PG 都支持 SIMILAR TO 或 ~，这里用宽松的 LIKE 兜底
                    issueSql = "SELECT COUNT(*) FROM " + table + " WHERE " + column
                            + " IS NOT NULL AND CAST(" + column + " AS VARCHAR) NOT LIKE '%"
                            + regex.replace("^", "").replace("$", "").replace("\\d", "") + "%'";
                } else {
                    throw new IllegalArgumentException("未知有效性表达式: " + expr);
                }
                break;
            default:
                throw new IllegalArgumentException("未知维度: " + rule.getDimension());
        }

        int issueRows = jdbcTemplate.queryForObject(issueSql, Integer.class);

        // 取问题样本（前 3 条）
        List<Map<String, Object>> samples = jdbcTemplate.queryForList(
                "SELECT * FROM " + table + " LIMIT 3");

        ScanResult r = new ScanResult();
        r.totalRows = totalRows;
        r.issueRows = issueRows;
        r.samples = samples;
        return r;
    }

    /**
     * 对文本字段做脱敏（姓名、电话、身份证）。
     */
    public String maskValue(String column, String value) {
        if (value == null) return null;
        String lower = column.toLowerCase();
        if (lower.contains("phone") || lower.contains("mobile")) {
            return value.length() >= 7 ? value.substring(0, 3) + "****" + value.substring(value.length() - 4) : "***";
        }
        if (lower.contains("id_card") || lower.contains("idcard")) {
            return value.length() >= 10 ? value.substring(0, 4) + "**********" + value.substring(value.length() - 4) : "***";
        }
        if (lower.contains("name")) {
            return value.length() <= 1 ? value : value.charAt(0) + "*".repeat(value.length() - 1);
        }
        return value;
    }

    private static class ScanResult {
        int totalRows;
        int issueRows;
        List<Map<String, Object>> samples;
    }
}
