package com.hospital.dto;

import com.hospital.domain.enums.OrderCategory;
import com.hospital.domain.enums.OrderType;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 住院医嘱开立请求。
 */
@Data
public class OrderCreateRequest {

    @NotNull(message = "住院号不能为空")
    private Long admissionId;

    @NotNull(message = "患者ID不能为空")
    private Long patientId;

    @NotNull(message = "医嘱类型不能为空")
    private OrderType orderType;

    @NotNull(message = "医嘱类别不能为空")
    private OrderCategory category;

    @NotBlank(message = "医嘱内容不能为空")
    private String content;

    /** 药品类：用法/剂量/频次/天数 */
    private String usage;
    private String dosage;
    private String frequency;
    private Integer days;
}
