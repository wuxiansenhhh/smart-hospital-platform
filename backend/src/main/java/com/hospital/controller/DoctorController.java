package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.Doctor;
import com.hospital.service.DoctorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 医生接口。
 */
@Tag(name = "医生", description = "按科室查询医生列表")
@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService doctorService;

    @GetMapping
    public ApiResponse<List<Doctor>> list(@RequestParam Long deptId) {
        return ApiResponse.ok(doctorService.listByDept(deptId));
    }
}
