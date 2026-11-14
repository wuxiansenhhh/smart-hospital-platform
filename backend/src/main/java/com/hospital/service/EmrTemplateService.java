package com.hospital.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.domain.EmrTemplate;
import com.hospital.repository.EmrTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 病历模板服务：模板管理 + 模板渲染（替换 {{key}} 占位符）+ 简易 AI 辅助草稿。
 */
@Service
@RequiredArgsConstructor
public class EmrTemplateService {

    private final EmrTemplateRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<EmrTemplate> listAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public List<EmrTemplate> listGlobal() {
        return repository.findByEnabledAndScope(1, "GLOBAL");
    }

    @Transactional(readOnly = true)
    public List<EmrTemplate> listVisible(Long deptId, Long doctorId) {
        if (deptId == null && doctorId == null) return listGlobal();
        return repository.findVisibleToDoctor(deptId, doctorId);
    }

    @Transactional(readOnly = true)
    public EmrTemplate get(Long id) {
        return repository.findById(id).orElse(null);
    }

    @Transactional
    public EmrTemplate save(EmrTemplate t) {
        return repository.save(t);
    }

    /**
     * 用 values 里的字段填充 contentTemplate，返回渲染后的病历内容。
     */
    public String render(EmrTemplate tpl, Map<String, String> values) {
        if (tpl == null || tpl.getContentTemplate() == null) return "";
        String s = tpl.getContentTemplate();
        Pattern p = Pattern.compile("\\{\\{(\\w+)\\}\\}");
        Matcher m = p.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1);
            String val = values != null ? values.getOrDefault(key, "") : "";
            m.appendReplacement(sb, Matcher.quoteReplacement(val == null ? "" : val));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * 简易"AI 辅助草稿"：基于主诉 + 诊断关键词组合生成一段现病史草稿。
     * 不调用外部模型，基于规则的模板化拼接，标注为 AI 建议。
     */
    public String generateDraft(String chiefComplaint, String diagnosis) {
        StringBuilder sb = new StringBuilder();
        sb.append("【AI 辅助建议·仅供参考】\n");
        if (chiefComplaint == null || chiefComplaint.trim().isEmpty()) {
            sb.append("（请先填写主诉）");
            return sb.toString();
        }
        sb.append("患者因「").append(chiefComplaint.trim()).append("」");
        sb.append("于").append(java.time.LocalDate.now().toString()).append("来院就诊。");
        if (diagnosis != null && !diagnosis.trim().isEmpty()) {
            sb.append("初步诊断为「").append(diagnosis.trim()).append("」。");
        }
        sb.append("患者自述上述症状逐渐加重，影响日常活动，遂来我院门诊进一步诊治。");
        sb.append("既往史、个人史、家族史待详细补充。\n\n");
        sb.append("——以上为 AI 基于主诉生成的现病史草稿，请医生核对修改后提交——");
        return sb.toString();
    }

    /** 把结构化字段定义 JSON 文本解析为 List */
    public List<Map<String, Object>> parseStructure(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            return objectMapper.readValue(json, List.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
