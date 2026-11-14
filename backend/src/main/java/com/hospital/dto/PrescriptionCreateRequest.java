package com.hospital.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.util.List;

/**
 * 开具处方请求。
 */
@Data
public class PrescriptionCreateRequest {

    @NotNull(message = "就诊ID不能为空")
    private Long visitId;

    @Valid
    @NotEmpty(message = "处方明细不能为空")
    private List<ItemRequest> items;

    @Data
    public static class ItemRequest {

        @NotNull(message = "药品不能为空")
        private Long drugId;

        @NotNull
        @Min(value = 1, message = "数量至少为1")
        private Integer quantity;

        /** 用法：口服/静脉滴注/肌注/外用 */
        @NotBlank(message = "用法不能为空")
        private String usage;

        /** 每次剂量，如 0.5g */
        private String dosage;

        /** 频次：qd/bid/tid/prn */
        private String frequency;

        /** 疗程天数 */
        private Integer days;
    }
}
