package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 护理记录录入请求。
 */
@Data
public class NursingRecordRequest {

    @NotNull(message = "住院号不能为空")
    private Long admissionId;

    @NotNull(message = "患者ID不能为空")
    private Long patientId;

    private Double temperature;
    private Integer pulse;
    private Integer respiration;
    private Integer systolic;
    private Integer diastolic;
    private Integer spo2;
    private Integer painScore;
    private String consciousness;
    private String nursingMeasures;
    private String notes;
}
