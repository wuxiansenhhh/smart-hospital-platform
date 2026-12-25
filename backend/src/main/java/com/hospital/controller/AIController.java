package com.hospital.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * AI 辅助诊断控制器：转发请求到 ai-service（FastAPI）。
 *
 * <p>ECG 心电判读调用 FastAPI 的 /api/models/ecg/predict 端点，
 * 返回 5 类诊断概率：NORM / MI / STTC / CD / HYP。</p>
 */
@RestController
@RequestMapping("/api/ai")
public class AIController {

    private final RestTemplate restTemplate;

    @Value("${app.ai-service-url:http://localhost:8000}")
    private String aiServiceUrl;

    @Value("${app.agent-service-url:http://localhost:8001}")
    private String agentServiceUrl;

    public AIController() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(30000);
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * AI 心电判读接口
     * 前端传 ECG .npy 文件路径，后端转发到 ai-service 进行双分支神经网络推理
     */
    @PostMapping("/ecg")
    public ResponseEntity<Map<String, Object>> predictECG(@RequestBody Map<String, String> request) {
        String filePath = request.get("filePath");

        if (filePath == null || filePath.isEmpty()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "缺少 filePath 参数");
        }

        try {
            // 构建 FastAPI 请求体
            Map<String, Object> body = new HashMap<>();
            body.put("file_path", filePath);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            // 调用 AI 服务：POST /api/models/ecg/predict
            String url = aiServiceUrl + "/api/models/ecg/predict";
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);

            if (response == null) {
                return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "AI 服务返回空响应");
            }

            response.put("status", "success");
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "AI 服务调用失败: " + e.getMessage());
        }
    }

    /**
     * AI 生成病历草稿接口
     * 前端传人主诉/现病史/查体，后端转发到 FastAPI 生成结构化病历 JSON
     */
    @PostMapping("/medical-record/generate")
    public ResponseEntity<Map<String, Object>> generateMedicalRecord(@RequestBody Map<String, String> request) {
        try {
            Map<String, Object> body = new HashMap<>(request);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            String url = aiServiceUrl + "/api/ai/medical-record/generate";
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);

            if (response == null) {
                return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "AI 服务返回空响应");
            }

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "AI 病历生成失败: " + e.getMessage());
        }
    }

    /**
     * 临床辅助决策多智能体对话接口（转发到 agent-service，端口 8001）
     */
    @PostMapping("/agent/chat")
    public ResponseEntity<Map<String, Object>> agentChat(@RequestBody Map<String, String> request) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, String>> entity = new HttpEntity<>(request, headers);

            String url = agentServiceUrl + "/api/agent/chat";
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);

            if (response == null) {
                return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "多智能体服务返回空响应");
            }
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "多智能体服务调用失败: " + e.getMessage());
        }
    }

    /**
     * 启动 LangGraph 智能随访（转发到 agent-service 8001）。
     *
     * <p>请求体：{@code {"patient": {...}, "thread_id": "可选", "feedback": "可选"}}；
     * 响应包含风险分层、康复计划、随访问卷、随访任务与人工升级结论。</p>
     */
    @PostMapping("/followup/start")
    public ResponseEntity<Map<String, Object>> followupStart(@RequestBody Map<String, Object> request) {
        return postToAgent("/api/agents/followup/start", request, "随访服务启动失败");
    }

    /**
     * 提交患者随访反馈：同一 thread_id 上继续运行，异常反馈触发人工升级。
     */
    @PostMapping("/followup/{threadId}/feedback")
    public ResponseEntity<Map<String, Object>> followupFeedback(@PathVariable String threadId,
                                                                @RequestBody Map<String, Object> request) {
        return postToAgent("/api/agents/followup/" + threadId + "/feedback", request, "随访反馈处理失败");
    }

    /**
     * 查询随访会话状态（风险、问卷、任务、审计轨迹）。
     */
    @GetMapping("/followup/{threadId}")
    public ResponseEntity<Map<String, Object>> followupState(@PathVariable String threadId) {
        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(
                    agentServiceUrl + "/api/agents/followup/" + threadId, Map.class);
            return ResponseEntity.ok(response.getBody());
        } catch (Exception e) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "随访状态查询失败: " + e.getMessage());
        }
    }

    private ResponseEntity<Map<String, Object>> postToAgent(String path, Map<String, Object> body, String errorPrefix) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(agentServiceUrl + path, entity, Map.class);
            if (response == null) {
                return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "多智能体服务返回空响应");
            }
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, errorPrefix + ": " + e.getMessage());
        }
    }

    /**
     * 多智能体服务健康检查（转发到 agent-service）
     */
    @GetMapping("/agent/health")
    public ResponseEntity<Map<String, Object>> agentHealth() {
        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(
                    agentServiceUrl + "/api/agent/health", Map.class);
            return ResponseEntity.ok(response.getBody());
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("status", "error");
            result.put("message", "多智能体服务不可用");
            result.put("detail", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(result);
        }
    }

    /**
     * 检查 AI 服务健康状态
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(
                    aiServiceUrl + "/api/health", Map.class);
            return ResponseEntity.ok(response.getBody());
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("status", "error");
            result.put("message", "AI 服务不可用");
            result.put("detail", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(result);
        }
    }

    private ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("status", "error");
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
