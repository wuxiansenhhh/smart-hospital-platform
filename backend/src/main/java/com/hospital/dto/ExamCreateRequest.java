package com.hospital.dto;

import com.hospital.domain.enums.ExamType;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * 检查/检验开单请求。
 */
@Data
public class ExamCreateRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    @NotNull(message = "检查类型不能为空")
    private ExamType examType;

    @NotBlank(message = "项目名称不能为空")
    private String itemName;

    /** 临床诊断/申请备注 */
    private String clinicalNote;

    /** 费用（缺省由后端按类型估算） */
    private BigDecimal fee;
}
