package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

/**
 * 创建预约（挂号）请求。
 */
@Data
public class AppointmentCreateRequest {

    @NotNull(message = "患者不能为空")
    private Long patientId;

    @NotNull(message = "号源不能为空")
    private Long scheduleId;
}
