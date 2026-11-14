package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 抢救记录创建/更新请求。
 */
@Data
public class RescueRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    private String leadDoctor;
    private String anesthesiologist;
    private String nurses;
    private String rescueDiagnosis;
    private String rescueProcess;
    private String medications;

    @NotBlank(message = "转归不能为空")
    private String outcome;
}
