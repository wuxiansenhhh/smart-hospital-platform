package com.hospital.dto;

import com.hospital.domain.enums.WoundClass;
import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 手术术中/术后记录请求（手术经过、术中情况、术后诊断）。
 */
@Data
public class SurgeryRecordRequest {

    @NotNull(message = "手术ID不能为空")
    private Long surgeryId;

    private String procedureName;

    private String postOpDiagnosis;

    private String procedureDetail;

    private String findings;

    private Integer bloodLoss;

    private Integer bloodTransfusion;

    private Integer urineOutput;

    private String specimen;

    private WoundClass woundClass;
}
