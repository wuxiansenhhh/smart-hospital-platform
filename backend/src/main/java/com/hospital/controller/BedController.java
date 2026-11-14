package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.Bed;
import com.hospital.service.InpatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 床位管理接口：全院床位一览。
 */
@Tag(name = "床位管理", description = "全院床位状态")
@RestController
@RequestMapping("/api/beds")
@RequiredArgsConstructor
public class BedController {

    private final InpatientService inpatientService;

    @GetMapping
    public ApiResponse<List<Bed>> list() {
        return ApiResponse.ok(inpatientService.listBeds());
    }
}
