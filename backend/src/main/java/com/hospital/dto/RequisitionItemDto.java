package com.hospital.dto;

import lombok.Data;

/**
 * 药房请领明细（请求/审核复用）。
 */
@Data
public class RequisitionItemDto {

    /** 明细ID（审核/出库时用） */
    private Long itemId;

    private Long drugId;

    private String drugCode;

    private String drugName;

    private String spec;

    private String unit;

    /** 申请数量 */
    private Integer quantity;

    /** 审核数量 */
    private Integer approvedQuantity;
}
