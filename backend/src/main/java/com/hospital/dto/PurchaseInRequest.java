package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 药品采购入库请求（按批次入库）。
 */
@Data
public class PurchaseInRequest {

    @NotNull(message = "药品ID不能为空")
    private Long drugId;

    @NotBlank(message = "批号不能为空")
    private String batchNo;

    private LocalDate productionDate;

    @NotNull(message = "效期不能为空")
    private LocalDate expiryDate;

    @NotNull(message = "入库数量不能为空")
    @Min(0)
    private Integer quantity;

    private BigDecimal purchasePrice;

    private BigDecimal retailPrice;

    private String supplier;

    private String location;

    private String note;
}
