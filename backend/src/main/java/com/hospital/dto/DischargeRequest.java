package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

/**
 * 出院办理请求。
 */
@Data
public class DischargeRequest {

    @NotBlank(message = "出院诊断不能为空")
    private String dischargeDiagnosis;

    private String dischargeSummary;
}
