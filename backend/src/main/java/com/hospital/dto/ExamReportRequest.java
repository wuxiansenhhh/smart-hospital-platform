package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

/**
 * 医技报告提交请求。
 */
@Data
public class ExamReportRequest {

    @NotBlank(message = "报告内容不能为空")
    private String reportText;

    @NotBlank(message = "报告结论不能为空")
    private String reportConclusion;
}
