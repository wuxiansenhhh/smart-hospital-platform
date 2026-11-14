package com.hospital.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 患者响应视图（身份证号、手机号已脱敏）。
 */
@Data
@AllArgsConstructor
public class PatientVO {

    private Long id;
    private String name;
    private Integer gender;
    /** 已脱敏 */
    private String idCard;
    /** 已脱敏 */
    private String phone;
    private LocalDate birthDate;
    private String address;
    private LocalDateTime createdAt;
}
