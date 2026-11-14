package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 药房请领申请请求。
 */
@Data
public class RequisitionRequest {

    private Long requestDeptId;

    private String requestDeptName;

    private String applicantName;

    @NotEmpty(message = "请领明细不能为空")
    private List<RequisitionItemDto> items;

    private String note;
}
