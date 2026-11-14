package com.hospital.dto;

import com.hospital.domain.enums.VisitOutcome;
import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 急诊就诊结束请求（填写转归）。
 */
@Data
public class EmergencyVisitCompleteRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    private String diagnosis;
    private String treatmentPlan;
    @NotNull(message = "转归不能为空")
    private VisitOutcome outcome;
}
