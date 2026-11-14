package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 麻醉记录请求：诱导/维持用药、麻醉事件、生命体征、并发症、术后评估。
 */
@Data
public class AnesthesiaRecordRequest {

    @NotNull(message = "手术ID不能为空")
    private Long surgeryId;

    private Long anesthesiologistId;

    private String anesthesiologistName;

    private String induction;

    private String maintenance;

    private String medication;

    private String events;

    private String vitalSigns;

    private Integer infusionVolume;

    private String complication;

    private String postOpAssessment;
}
