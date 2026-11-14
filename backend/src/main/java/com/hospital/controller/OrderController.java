package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.InpatientOrder;
import com.hospital.dto.OrderCreateRequest;
import com.hospital.service.InpatientOrderService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 住院医嘱接口：开立 / 停止 / 取消 / 查询。
 */
@Tag(name = "住院医嘱", description = "长期/临时医嘱管理")
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final InpatientOrderService orderService;

    /** 开立医嘱（医生）。 */
    @PostMapping
    public ApiResponse<InpatientOrder> create(@Valid @RequestBody OrderCreateRequest req,
                                              @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(orderService.create(req, userId));
    }

    /** 停止医嘱。 */
    @PostMapping("/{id}/stop")
    public ApiResponse<InpatientOrder> stop(@PathVariable Long id,
                                            @RequestAttribute(value = AuthInterceptor.ATTR_USER_ID, required = false) Long userId,
                                            @RequestBody(required = false) StopCancelRequest req) {
        String reason = req != null ? req.reason : null;
        return ApiResponse.ok(orderService.stop(id, userId, reason));
    }

    /** 作废医嘱（医生操作，带原因）。 */
    @PostMapping("/{id}/cancel")
    public ApiResponse<InpatientOrder> cancel(@PathVariable Long id,
                                              @RequestAttribute(value = AuthInterceptor.ATTR_USER_ID, required = false) Long userId,
                                              @RequestBody(required = false) StopCancelRequest req) {
        String reason = req != null ? req.reason : null;
        return ApiResponse.ok(orderService.cancel(id, userId, reason));
    }

    /** 某次住院的医嘱。 */
    @GetMapping("/admission/{admissionId}")
    public ApiResponse<List<InpatientOrder>> byAdmission(@PathVariable Long admissionId) {
        return ApiResponse.ok(orderService.listByAdmission(admissionId));
    }

    /** 患者全部医嘱。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<InpatientOrder>> byPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(orderService.listByPatient(patientId));
    }

    /** 执行中的医嘱（护士站）。 */
    @GetMapping("/active")
    public ApiResponse<List<InpatientOrder>> active() {
        return ApiResponse.ok(orderService.listActive());
    }

    /** 已校对待执行医嘱（护士站）。 */
    @GetMapping("/checked")
    public ApiResponse<List<InpatientOrder>> checked() {
        return ApiResponse.ok(orderService.listChecked());
    }

    /** 已执行医嘱（护士站）。 */
    @GetMapping("/executed")
    public ApiResponse<List<InpatientOrder>> executed() {
        return ApiResponse.ok(orderService.listExecuted());
    }

    /** 历史医嘱：已停止 / 已作废 / 草稿 */
    @GetMapping("/history")
    public ApiResponse<List<InpatientOrder>> history() {
        return ApiResponse.ok(orderService.listHistory());
    }

    // ---- 护士执行流程 ----

    /** 校对医嘱（ACTIVE → CHECKED）。 */
    @PostMapping("/{id}/check")
    public ApiResponse<InpatientOrder> check(@PathVariable Long id,
                                             @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(orderService.check(id, userId));
    }

    @Data
    public static class StopCancelRequest {
        /** 停止/作废原因 */
        private String reason;
    }

    @Data
    public static class ExecuteRequest {
        private Integer executedQuantity;
    }

    /** 执行医嘱（CHECKED → EXECUTED）。 */
    @PostMapping("/{id}/execute")
    public ApiResponse<InpatientOrder> execute(@PathVariable Long id,
                                               @RequestBody(required = false) ExecuteRequest req,
                                               @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(orderService.execute(id, userId, req != null ? req.getExecutedQuantity() : null));
    }

    /** 撤销校对（CHECKED → ACTIVE）。 */
    @PostMapping("/{id}/undo-check")
    public ApiResponse<InpatientOrder> undoCheck(@PathVariable Long id) {
        return ApiResponse.ok(orderService.undoCheck(id));
    }

    /** 撤销执行（EXECUTED → CHECKED）。 */
    @PostMapping("/{id}/undo-execute")
    public ApiResponse<InpatientOrder> undoExecute(@PathVariable Long id) {
        return ApiResponse.ok(orderService.undoExecute(id));
    }
}
