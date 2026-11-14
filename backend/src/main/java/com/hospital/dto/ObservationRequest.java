package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 急诊留观收住/出院请求。
 */
@Data
public class ObservationRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    private String bedNo;
    private String obsDiagnosis;
    private String obsProgress;
    private String dischargeDestination;
}
