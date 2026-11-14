package com.hospital.dto;

import com.hospital.domain.enums.AsaStatus;
import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 术前评估/麻醉访视请求（由麻醉医师填写）。
 */
@Data
public class PreOpAssessmentRequest {

    @NotNull(message = "申请单ID不能为空")
    private Long applyId;

    @NotNull(message = "麻醉医师ID不能为空")
    private Long anesthesiologistId;

    @NotNull(message = "ASA分级不能为空")
    private AsaStatus asaStatus;

    private String anesthesiologistName;

    private String pastHistory;

    private String allergy;

    private String airway;

    private String labSummary;

    private String anesthesiaPlan;
}
