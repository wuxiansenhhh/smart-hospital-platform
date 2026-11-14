package com.hospital.dto;

import lombok.Data;

import java.util.List;

@Data
public class SupplyRequisitionRequest {
    private Long deptId;
    private String deptName;
    private String applicantName;
    private String purpose;
    private String note;
    private List<Item> items;

    @Data
    public static class Item {
        private Long supplyId;
        private Integer quantity;
    }
}
