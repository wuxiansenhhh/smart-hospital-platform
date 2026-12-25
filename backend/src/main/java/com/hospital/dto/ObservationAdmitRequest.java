package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 6.2D 床位关联入观请求。
 *
 * <p>只接收业务输入：患者身份、床位资源、operatorId、demoData 一律由服务端确定，
 * 客户端不得提供。</p>
 */
@Data
public class ObservationAdmitRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    @NotBlank(message = "留观诊断不能为空")
    private String obsDiagnosis;

    private String obsProgress;
}
