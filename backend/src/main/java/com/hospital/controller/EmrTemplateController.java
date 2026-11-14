package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.EmrTemplate;
import com.hospital.service.EmrTemplateService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "病历模板", description = "EMR 模板管理与渲染")
@RestController
@RequestMapping("/api/emr-template")
@RequiredArgsConstructor
public class EmrTemplateController {

    private final EmrTemplateService service;

    @GetMapping("/list")
    public ApiResponse<List<EmrTemplate>> list(
            @RequestParam(value = "deptId", required = false) Long deptId,
            @RequestParam(value = "doctorId", required = false) Long doctorId) {
        return ApiResponse.ok(service.listVisible(deptId, doctorId));
    }

    @GetMapping("/all")
    public ApiResponse<List<EmrTemplate>> all() {
        return ApiResponse.ok(service.listAll());
    }

    @GetMapping("/{id}")
    public ApiResponse<EmrTemplate> get(@PathVariable Long id) {
        return ApiResponse.ok(service.get(id));
    }

    @PostMapping
    public ApiResponse<EmrTemplate> save(@RequestBody EmrTemplate tpl) {
        return ApiResponse.ok(service.save(tpl));
    }

    /**
     * 根据模板 + 字段值渲染病历内容。
     */
    @PostMapping("/{id}/render")
    public ApiResponse<String> render(@PathVariable Long id, @RequestBody RenderRequest req) {
        EmrTemplate tpl = service.get(id);
        if (tpl == null) return ApiResponse.error(404, "模板不存在");
        return ApiResponse.ok(service.render(tpl, req.values));
    }

    /**
     * 简易 AI 辅助草稿：输入主诉 + 诊断 → 生成现病史草稿。
     */
    @PostMapping("/ai-draft")
    public ApiResponse<String> aiDraft(@RequestBody AiDraftRequest req) {
        return ApiResponse.ok(service.generateDraft(req.chiefComplaint, req.diagnosis));
    }

    @Data
    public static class RenderRequest {
        private Map<String, String> values;
    }

    @Data
    public static class AiDraftRequest {
        private String chiefComplaint;
        private String diagnosis;
    }
}
