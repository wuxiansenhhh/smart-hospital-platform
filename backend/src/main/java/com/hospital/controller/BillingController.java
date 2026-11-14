package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Payment;
import com.hospital.domain.enums.PayChannel;
import com.hospital.service.BillingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 收费接口：待缴查询 / 收费 / 日报。
 */
@Tag(name = "门诊收费", description = "费用查询、结算、发票")
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
public class BillingController {

    private final BillingService billingService;

    /** 患者待缴费用。 */
    @GetMapping("/unpaid")
    public ApiResponse<List<ChargeItem>> unpaid(@RequestParam Long patientId) {
        return ApiResponse.ok(billingService.listUnpaidByPatient(patientId));
    }

    @GetMapping("/visit/{visitId}")
    public ApiResponse<List<ChargeItem>> byVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(billingService.listByVisit(visitId));
    }

    /** 收费：患者全部未缴一次结清，返回发票。 */
    @PostMapping("/pay")
    public ApiResponse<Payment> pay(@RequestBody Map<String, Object> body,
                                    @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long cashierId) {
        Long patientId = Long.valueOf(String.valueOf(body.get("patientId")));
        PayChannel channel = PayChannel.valueOf(String.valueOf(body.get("channel")));
        return ApiResponse.ok(billingService.payByPatient(patientId, channel, cashierId));
    }

    /** 收费日报（默认今日）。 */
    @GetMapping("/daily")
    public ApiResponse<Map<String, Object>> daily(
            @RequestParam(required = false) String date) {
        LocalDate d = (date == null || date.isEmpty())
                ? LocalDate.now()
                : LocalDate.parse(date);
        return ApiResponse.ok(billingService.dailyReport(d));
    }
}
