package com.hospital.dto;

import com.hospital.domain.enums.InteractionSeverity;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 合理用药审核结果。
 */
@Data
public class DrugCheckResult {

    /** 是否存在高危警示（HIGH） */
    private boolean hasHigh = false;

    /** 存在中等及以上警示（HIGH 或 MEDIUM） */
    private boolean hasWarning = false;

    private List<Warning> warnings = new ArrayList<>();

    @Data
    public static class Warning {
        /** 严重程度 */
        private InteractionSeverity severity;
        private String drugA;
        private String drugB;
        /** 相互作用机制 */
        private String mechanism;
        /** 临床建议 */
        private String recommendation;
        /** 可读提示 */
        private String message;
    }
}
