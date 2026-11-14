package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

/**
 * 药库盘点请求：实盘数量与系统账面对比，自动盘盈/盘亏并记流水。
 */
@Data
public class StockTakeRequest {

    @NotNull(message = "库存ID不能为空")
    private Long stockId;

    @NotNull(message = "实盘数量不能为空")
    @Min(0)
    private Integer actualQuantity;

    private String note;
}
