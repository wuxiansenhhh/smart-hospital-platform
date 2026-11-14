package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.util.List;

/**
 * 药房请领审核请求（含每条明细的审核数量）。
 */
@Data
public class ApproveRequest {

    @NotNull(message = "请领单ID不能为空")
    private Long requisitionId;

    @NotEmpty(message = "审核明细不能为空")
    private List<RequisitionItemDto> items;

    private String auditorName;

    /** true 通过 false 驳回 */
    private Boolean approved = true;
}
