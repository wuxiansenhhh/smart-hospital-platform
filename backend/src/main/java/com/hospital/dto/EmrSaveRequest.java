package com.hospital.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 保存门诊病历请求。
 */
@Data
public class EmrSaveRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    @NotBlank(message = "主诉不能为空")
    @Size(max = 500, message = "主诉最长500字")
    private String chiefComplaint;

    /** 现病史 */
    private String presentIllness;

    /** 既往史 */
    private String pastHistory;

    /** 查体 */
    private String physicalExam;

    @NotBlank(message = "诊断不能为空")
    @Size(max = 500, message = "诊断最长500字")
    private String diagnosis;

    /** 处置计划 */
    private String plan;
}
