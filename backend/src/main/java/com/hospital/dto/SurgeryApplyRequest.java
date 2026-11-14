package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * 手术申请单录入请求。
 */
@Data
public class SurgeryApplyRequest {

    @NotNull(message = "患者ID不能为空")
    private Long patientId;

    @NotNull(message = "科室ID不能为空")
    private Long deptId;

    @NotBlank(message = "术前诊断不能为空")
    private String preOpDiagnosis;

    @NotBlank(message = "拟施手术不能为空")
    private String proposedProcedure;

    private String surgerySite;

    private String patientPosition;

    /** 急缓：0 择期 / 1 限期 / 2 急诊 */
    private Integer urgency = 0;

    private LocalDate expectedDate;

    private String proposedAnesthesia;

    private String note;
}
