package com.hospital.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

/**
 * 知识库（RAG）控制器：转发请求到 rag-service（FastAPI，端口 8002）。
 *
 * <p>提供文档上传、列表、删除、混合检索与 RAG 问答能力。
 * RAG 服务基于 bge-small-zh 语义向量 + BM25 关键词 + RRF 融合检索。</p>
 */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final RestTemplate restTemplate;

    @Value("${app.rag-service-url:http://localhost:8002}")
    private String ragServiceUrl;

    public KnowledgeController() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000); // RAG 首次向量化较慢
        this.restTemplate = new RestTemplate(factory);
    }

    /** 索引状态 */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        try {
            ResponseEntity<Map> resp = restTemplate.getForEntity(
                    ragServiceUrl + "/api/rag/status", Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(503, "RAG 服务不可用: " + e.getMessage());
        }
    }

    /** 文档列表 */
    @GetMapping("/documents")
    public ResponseEntity<Map<String, Object>> documents() {
        try {
            ResponseEntity<Map> resp = restTemplate.getForEntity(
                    ragServiceUrl + "/api/rag/documents", Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(503, "知识库服务不可用: " + e.getMessage());
        }
    }

    /** 上传文档（multipart） */
    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "source", required = false) String source) {
        try {
            // 构造 multipart 转发
            org.springframework.util.LinkedMultiValueMap<String, Object> body =
                    new org.springframework.util.LinkedMultiValueMap<>();
            body.add("file", new org.springframework.core.io.ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            });
            if (title != null) body.add("title", title);
            if (source != null) body.add("source", source);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            HttpEntity<org.springframework.util.LinkedMultiValueMap<String, Object>> entity =
                    new HttpEntity<>(body, headers);

            @SuppressWarnings({"rawtypes", "unchecked"})
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                    ragServiceUrl + "/api/rag/documents/upload", entity, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(500, "文档上传失败: " + e.getMessage());
        }
    }

    /** 删除文档 */
    @DeleteMapping("/documents/{docId}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String docId) {
        try {
            restTemplate.delete(ragServiceUrl + "/api/rag/documents/" + docId);
            Map<String, Object> body = new HashMap<>();
            body.put("doc_id", docId);
            body.put("deleted", true);
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            return errorResponse(503, "删除失败: " + e.getMessage());
        }
    }

    /** 混合检索（不生成答案） */
    @PostMapping("/search")
    public ResponseEntity<Map<String, Object>> search(@RequestBody Map<String, Object> request) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            @SuppressWarnings({"rawtypes", "unchecked"})
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                    ragServiceUrl + "/api/rag/search", entity, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(503, "检索失败: " + e.getMessage());
        }
    }

    /** RAG 问答 */
    @PostMapping("/ask")
    public ResponseEntity<Map<String, Object>> ask(@RequestBody Map<String, Object> request) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            @SuppressWarnings({"rawtypes", "unchecked"})
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                    ragServiceUrl + "/api/rag/ask", entity, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return errorResponse(503, "问答失败: " + e.getMessage());
        }
    }

    private ResponseEntity<Map<String, Object>> errorResponse(int status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("status", "error");
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
