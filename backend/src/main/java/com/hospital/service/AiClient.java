package com.hospital.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.dto.EmrQcVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * AI 服务客户端：调用 ai-service（FastAPI）的质控等接口。
 *
 * <p>降级策略：AI 服务不可用时不抛异常，返回"默认通过"结果，保证核心诊疗流程不被阻断。</p>
 */
@Service
public class AiClient {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${app.ai-service-url:http://localhost:8000}")
    private String aiServiceUrl;

    public AiClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * 病历质控。AI 不可用时返回 score=100、aiAvailable=false。
     */
    public EmrQcVO emrQc(String emrText) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("emrText", emrText);
            body.put("recordType", "OUTPATIENT");

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<String> resp =
                    restTemplate.postForEntity(aiServiceUrl + "/ai/emr-qc", entity, String.class);
            JsonNode node = objectMapper.readTree(resp.getBody());

            EmrQcVO vo = new EmrQcVO();
            vo.setRequestId(node.path("requestId").asText(""));
            vo.setScore(node.path("score").asInt(100));
            for (JsonNode i : node.path("issues")) {
                EmrQcVO.Issue issue = new EmrQcVO.Issue();
                issue.setType(i.path("type").asText());
                issue.setSeverity(i.path("severity").asText());
                issue.setField(i.path("field").asText());
                issue.setMessage(i.path("message").asText());
                issue.setSuggestion(i.path("suggestion").asText(null));
                vo.getIssues().add(issue);
            }
            return vo;
        } catch (Exception e) {
            EmrQcVO fallback = new EmrQcVO();
            fallback.setRequestId("fallback");
            fallback.setScore(100);
            fallback.setIssues(Collections.emptyList());
            fallback.setAiAvailable(false);
            return fallback;
        }
    }
}
