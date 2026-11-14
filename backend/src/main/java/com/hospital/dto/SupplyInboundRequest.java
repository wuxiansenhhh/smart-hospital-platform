package com.hospital.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class SupplyInboundRequest {
    private Long supplyId;
    private String batchNo;
    private Integer quantity;
    private String inboundNo;
    private LocalDate expiryDate;
}
