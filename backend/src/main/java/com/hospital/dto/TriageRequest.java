package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 急诊分诊录入请求。
 */
@Data
public class TriageRequest {

    @NotNull(message = "患者ID不能为空")
    private Long patientId;

    @NotBlank(message = "主诉不能为空")
    private String chiefComplaint;

    private Double temperature;
    private Integer pulse;
    private Integer respiration;
    private Integer systolic;
    private Integer diastolic;
    private Integer spo2;
    private String consciousness;
}
