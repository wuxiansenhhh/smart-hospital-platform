package com.hospital.dto;

import com.hospital.domain.enums.AnesthesiaType;
import lombok.Data;

import javax.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * 手术排程请求：分配手术室、手术团队与麻醉方式，生成手术记录。
 */
@Data
public class SurgeryScheduleRequest {

    @NotNull(message = "申请单ID不能为空")
    private Long applyId;

    @NotNull(message = "手术室ID不能为空")
    private Long roomId;

    @NotNull(message = "主刀医生ID不能为空")
    private Long surgeonId;

    private String surgeonName;

    private Long assistantId;
    private String assistantName;

    private Long anesthesiologistId;
    private String anesthesiologistName;

    private Long scrubNurseId;
    private String scrubNurseName;

    private Long circulatingNurseId;
    private String circulatingNurseName;

    private LocalDateTime scheduledStart;

    private AnesthesiaType anesthesiaType;
}
