package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * 入院登记请求。
 */
@Data
public class AdmitRequest {

    @NotNull(message = "患者ID不能为空")
    private Long patientId;

    @NotNull(message = "科室ID不能为空")
    private Long deptId;

    @NotNull(message = "主管医生ID不能为空")
    private Long doctorId;

    @NotNull(message = "床位ID不能为空")
    private Long bedId;

    @NotBlank(message = "入院诊断不能为空")
    private String admissionDiagnosis;

    private BigDecimal deposit;
}
