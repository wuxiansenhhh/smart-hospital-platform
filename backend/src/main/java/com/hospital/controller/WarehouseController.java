package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.Drug;
import com.hospital.domain.DrugRequisition;
import com.hospital.domain.DrugStock;
import com.hospital.domain.StockMovement;
import com.hospital.dto.ApproveRequest;
import com.hospital.dto.PurchaseInRequest;
import com.hospital.dto.RequisitionRequest;
import com.hospital.dto.StockTakeRequest;
import com.hospital.service.WarehouseService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 药库管理接口：采购入库 / 批次库存与效期 / 药房请领（申请-审核-出库）/ 盘点 / 药品目录。
 */
@Tag(name = "药库管理", description = "采购入库/批次库存/效期/请领/盘点")
@RestController
@RequestMapping("/api/warehouse")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;

    /** 采购入库（按批次）。 */
    @PostMapping("/purchase-in")
    public ApiResponse<DrugStock> purchaseIn(@Valid @RequestBody PurchaseInRequest req,
                                             @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(warehouseService.purchaseIn(req, userId));
    }

    /** 库存列表（含近效期/过期标记）。 */
    @GetMapping("/stock")
    public ApiResponse<List<DrugStock>> listStock() {
        return ApiResponse.ok(warehouseService.listStock());
    }

    /** 近效期预警（180 天内）。 */
    @GetMapping("/stock/near-expiry")
    public ApiResponse<List<DrugStock>> listNearExpiry() {
        return ApiResponse.ok(warehouseService.listNearExpiry());
    }

    /** 库存流水。 */
    @GetMapping("/movements")
    public ApiResponse<List<StockMovement>> listMovements() {
        return ApiResponse.ok(warehouseService.listMovements());
    }

    /** 按药品查流水。 */
    @GetMapping("/movements/drug/{drugId}")
    public ApiResponse<List<StockMovement>> listMovementsByDrug(@PathVariable Long drugId) {
        return ApiResponse.ok(warehouseService.listMovementsByDrug(drugId));
    }

    /** 药房请领申请。 */
    @PostMapping("/requisition")
    public ApiResponse<DrugRequisition> requisition(@Valid @RequestBody RequisitionRequest req,
                                                     @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(warehouseService.requisition(req, userId));
    }

    /** 请领单列表。 */
    @GetMapping("/requisitions")
    public ApiResponse<List<DrugRequisition>> listRequisitions() {
        return ApiResponse.ok(warehouseService.listRequisitions());
    }

    /** 请领单详情（含明细）。 */
    @GetMapping("/requisition/{id}")
    public ApiResponse<DrugRequisition> getRequisition(@PathVariable Long id) {
        return ApiResponse.ok(warehouseService.getRequisition(id));
    }

    /** 审核请领单。 */
    @PostMapping("/requisition/approve")
    public ApiResponse<DrugRequisition> approve(@Valid @RequestBody ApproveRequest req) {
        return ApiResponse.ok(warehouseService.approve(req));
    }

    /** 出库（FIFO 扣减批次库存，增加药房库存）。 */
    @PostMapping("/requisition/{id}/issue")
    public ApiResponse<DrugRequisition> issue(@PathVariable Long id,
                                              @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(warehouseService.issue(id, userId));
    }

    /** 盘点（实盘对比账面，自动盘盈/盘亏）。 */
    @PostMapping("/stock-take")
    public ApiResponse<StockMovement> stockTake(@Valid @RequestBody StockTakeRequest req,
                                                @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(warehouseService.stockTake(req, userId));
    }

    /** 药品目录（供入库/请领选药）。 */
    @GetMapping("/drugs")
    public ApiResponse<List<Drug>> listDrugs() {
        return ApiResponse.ok(warehouseService.listDrugs());
    }
}
