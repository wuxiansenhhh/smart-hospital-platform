package com.hospital.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 智能数据分析（Text-to-SQL）控制器：转发到 rag-service（端口 8002）。
 *
 * <p>自然语言 → DeepSeek 生成 SQL → 安全校验 → 只读执行 → 表格数据。
 * 安全边界：Python 侧已做 SELECT-only 校验、表白名单、危险函数拦截、行数限制。</p>
 */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final RestTemplate restTemplate;

    @Value("${app.rag-service-url:http://localhost:8002}")
    private String ragServiceUrl;

    public AnalyticsController() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        this.restTemplate = new RestTemplate(factory);
    }

    /** 可查询表结构白名单 */
    @GetMapping("/schema")
    public ResponseEntity<Map<String, Object>> schema() {
        try {
            ResponseEntity<Map> resp = restTemplate.getForEntity(
                    ragServiceUrl + "/api/analytics/schema", Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(503, "分析服务不可用: " + e.getMessage());
        }
    }

    /** 自然语言查询 */
    @PostMapping("/query")
    public ResponseEntity<Map<String, Object>> query(@RequestBody Map<String, Object> request) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            @SuppressWarnings({"rawtypes", "unchecked"})
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                    ragServiceUrl + "/api/analytics/query", entity, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (org.springframework.web.client.HttpStatusCodeException e) {
            // 透传下游错误（如 400 SQL 校验失败 / 503 服务不可用）
            String respBody = e.getResponseBodyAsString();
            String msg = "查询被拒绝";
            try {
                com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
                @SuppressWarnings("unchecked")
                Map<String, Object> errBody = om.readValue(respBody, Map.class);
                if (errBody.get("detail") != null) {
                    msg = String.valueOf(errBody.get("detail"));
                } else if (errBody.get("message") != null) {
                    msg = String.valueOf(errBody.get("message"));
                }
            } catch (Exception ignore) {
                // 解析失败用默认消息
            }
            Map<String, Object> body = new HashMap<>();
            body.put("status", "error");
            body.put("message", msg);
            return ResponseEntity.status(e.getRawStatusCode()).body(body);
        } catch (Exception e) {
            return errorResponse(503, "查询失败: " + e.getMessage());
        }
    }

    private ResponseEntity<Map<String, Object>> errorResponse(int status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("status", "error");
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
