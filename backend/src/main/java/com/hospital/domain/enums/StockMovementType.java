package com.hospital.domain.enums;

/**
 * 药库库存流水类型。
 */
public enum StockMovementType {
    /** 采购入库 */
    PURCHASE_IN,
    /** 药房请领出库 */
    REQUISITION_OUT,
    /** 盘盈 */
    STOCK_TAKE_PROFIT,
    /** 盘亏 */
    STOCK_TAKE_LOSS,
    /** 退货出库 */
    RETURN
}
