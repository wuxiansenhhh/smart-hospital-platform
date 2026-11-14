package com.hospital.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 病历质控结果（对应 ai-service POST /ai/emr-qc 响应）。
 */
@Data
public class EmrQcVO {

    private String requestId;

    /** 质控评分 0-100 */
    private int score = 100;

    private List<Issue> issues = new ArrayList<>();

    /** AI 服务是否可用（不可用时降级为默认通过，不阻断病历保存） */
    private boolean aiAvailable = true;

    @Data
    public static class Issue {
        /** COMPLETENESS / TERMINOLOGY / LOGIC */
        private String type;
        /** LOW / MEDIUM / HIGH */
        private String severity;
        private String field;
        private String message;
        private String suggestion;
    }
}
