package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 急诊接诊请求（医生接诊后填写病历）。
 */
@Data
public class EmergencyVisitRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    private String chiefComplaint;
    private String presentIllness;
    private String pastHistory;
    private String physicalExam;
    private String diagnosis;
    private String treatmentPlan;
}
