package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.enums.InteractionSeverity;
import com.hospital.dto.DrugCheckResult;
import com.hospital.service.DrugCheckService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 合理用药监测：药物相互作用 + 剂量上限 + 过敏史。
 */
@Tag(name = "合理用药", description = "药物相互作用/剂量/过敏史审核")
@RestController
@RequestMapping("/api/drug-check")
@RequiredArgsConstructor
public class DrugCheckController {

    private final DrugCheckService drugCheckService;

    /**
     * 只做相互作用审核（老接口兼容）。
     */
    @GetMapping("/interactions")
    public ApiResponse<DrugCheckResult> checkInteractions(
            @RequestParam(value = "drugIds", required = false) List<Long> drugIds) {
        DrugCheckResult result = new DrugCheckResult();
        List<Long> ids = drugIds == null ? Collections.emptyList() : drugIds;
        result.setWarnings(drugCheckService.checkInteractions(ids));
        result.setHasHigh(result.getWarnings().stream()
                .anyMatch(w -> w.getSeverity() == InteractionSeverity.HIGH));
        result.setHasWarning(!result.getWarnings().isEmpty());
        return ApiResponse.ok(result);
    }

    /**
     * 全量审核：相互作用 + 剂量上限 + 过敏史（需 patientId）。
     * <pre>
     * body 示例：
     * {
     *   "patientId": 1,
     *   "items": [ { "drugId": 1, "dailyDoseMg": 500 }, { "drugId": 2, "dailyDoseMg": 1000 } ]
     * }
     * </pre>
     */
    @PostMapping("/check-all")
    public ApiResponse<DrugCheckResult> checkAll(@RequestBody CheckAllRequest req) {
        List<DrugCheckService.DrugEntry> entries = new ArrayList<>();
        if (req.getItems() != null) {
            for (CheckAllRequest.Item it : req.getItems()) {
                entries.add(new DrugCheckService.DrugEntry(it.getDrugId(), it.getDailyDoseMg()));
            }
        }
        return ApiResponse.ok(drugCheckService.checkAll(entries, req.getPatientId()));
    }

    @Data
    public static class CheckAllRequest {
        private Long patientId;
        private List<Item> items;

        @Data
        public static class Item {
            private Long drugId;
            private Double dailyDoseMg;
        }
    }
}
