package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.AnesthesiaRecord;
import com.hospital.dto.AnesthesiaRecordRequest;
import com.hospital.service.AnesthesiaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 麻醉记录接口：保存/更新麻醉记录、开始/结束麻醉、查询。
 */
@Tag(name = "麻醉管理", description = "麻醉记录与用药/事件")
@RestController
@RequestMapping("/api/anesthesia")
@RequiredArgsConstructor
public class AnesthesiaController {

    private final AnesthesiaService anesthesiaService;

    /** 保存/更新麻醉记录。 */
    @PostMapping("/record")
    public ApiResponse<AnesthesiaRecord> save(@Valid @RequestBody AnesthesiaRecordRequest req) {
        return ApiResponse.ok(anesthesiaService.save(req));
    }

    /** 开始麻醉。 */
    @PostMapping("/surgery/{surgeryId}/start")
    public ApiResponse<AnesthesiaRecord> start(@PathVariable Long surgeryId) {
        return ApiResponse.ok(anesthesiaService.start(surgeryId));
    }

    /** 结束麻醉。 */
    @PostMapping("/surgery/{surgeryId}/finish")
    public ApiResponse<AnesthesiaRecord> finish(@PathVariable Long surgeryId) {
        return ApiResponse.ok(anesthesiaService.finish(surgeryId));
    }

    /** 按手术查询麻醉记录。 */
    @GetMapping("/surgery/{surgeryId}")
    public ApiResponse<AnesthesiaRecord> getBySurgery(@PathVariable Long surgeryId) {
        return ApiResponse.ok(anesthesiaService.getBySurgery(surgeryId));
    }

    /** 患者麻醉记录历史。 */
    @GetMapping("/patient/{patientId}")
    public ApiResponse<List<AnesthesiaRecord>> listByPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(anesthesiaService.listByPatient(patientId));
    }
}
