package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.Supply;
import com.hospital.domain.SupplyInventory;
import com.hospital.domain.SupplyRequisition;
import com.hospital.dto.SupplyInboundRequest;
import com.hospital.dto.SupplyRequisitionRequest;
import com.hospital.service.SupplyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 物资耗材 SPD 管理：字典 / 入库 / 申领 / 出库 / 库存预警。
 */
@Tag(name = "物资耗材", description = "SPD耗材管理")
@RestController
@RequestMapping("/api/supply")
@RequiredArgsConstructor
public class SupplyController {

    private final SupplyService supplyService;

    // ---------- 字典 ----------

    @GetMapping
    public ApiResponse<List<Supply>> list() {
        return ApiResponse.ok(supplyService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<Supply> get(@PathVariable Long id) {
        return ApiResponse.ok(supplyService.get(id));
    }

    @PostMapping
    public ApiResponse<Supply> save(@RequestBody Supply supply) {
        return ApiResponse.ok(supplyService.save(supply));
    }

    // ---------- 入库 ----------

    /** 耗材采购入库。 */
    @PostMapping("/inbound")
    public ApiResponse<SupplyInventory> inbound(@RequestBody SupplyInboundRequest req) {
        return ApiResponse.ok(supplyService.inbound(req));
    }

    /** 某耗材当前总库存。 */
    @GetMapping("/stock/{supplyId}")
    public ApiResponse<Integer> stock(@PathVariable Long supplyId) {
        return ApiResponse.ok(supplyService.totalStock(supplyId));
    }

    /** 批次库存列表。 */
    @GetMapping("/inventory")
    public ApiResponse<List<SupplyInventory>> inventory(@RequestParam(required = false) Long supplyId) {
        return ApiResponse.ok(supplyService.listInventory(supplyId));
    }

    /** 库存预警。 */
    @GetMapping("/low-stock")
    public ApiResponse<List<Supply>> lowStock() {
        return ApiResponse.ok(supplyService.lowStock());
    }

    // ---------- 申领 ----------

    @PostMapping("/requisition")
    public ApiResponse<SupplyRequisition> createRequisition(@RequestBody SupplyRequisitionRequest req,
                                                          @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(supplyService.createRequisition(req, userId));
    }

    @GetMapping("/requisition")
    public ApiResponse<List<SupplyRequisition>> listRequisitions() {
        return ApiResponse.ok(supplyService.listRequisitions());
    }

    /** 审批。 */
    @PostMapping("/requisition/{id}/approve")
    public ApiResponse<SupplyRequisition> approve(@PathVariable Long id,
                                                  @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(supplyService.approveRequisition(id, userId));
    }

    /** 驳回。 */
    @PostMapping("/requisition/{id}/reject")
    public ApiResponse<SupplyRequisition> reject(@PathVariable Long id,
                                                 @RequestParam(required = false) String reason) {
        return ApiResponse.ok(supplyService.rejectRequisition(id, reason));
    }

    /** 出库扣减库存。 */
    @PostMapping("/requisition/{id}/issue")
    public ApiResponse<SupplyRequisition> issue(@PathVariable Long id) {
        return ApiResponse.ok(supplyService.issueRequisition(id));
    }
}
