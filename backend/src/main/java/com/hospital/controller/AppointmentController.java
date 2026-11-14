package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.Appointment;
import com.hospital.dto.AppointmentCreateRequest;
import com.hospital.service.AppointmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 预约挂号接口。
 */
@Tag(name = "预约挂号", description = "创建/查询/取消预约")
@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;

    @PostMapping
    public ApiResponse<Appointment> create(@Valid @RequestBody AppointmentCreateRequest req) {
        return ApiResponse.ok(appointmentService.create(req));
    }

    @GetMapping("/{id}")
    public ApiResponse<Appointment> get(@PathVariable Long id) {
        return ApiResponse.ok(appointmentService.get(id));
    }

    @GetMapping
    public ApiResponse<List<Appointment>> list(@RequestParam Long patientId) {
        return ApiResponse.ok(appointmentService.listByPatient(patientId));
    }

    /** 今日患者列表（医生工作台）：可选 doctorId、status 过滤，默认查 BOOKED。 */
    @GetMapping("/today")
    public ApiResponse<List<Appointment>> today(
            @RequestParam(required = false) Long doctorId,
            @RequestParam(required = false, defaultValue = "BOOKED") String status) {
        return ApiResponse.ok(appointmentService.listToday(doctorId,
                com.hospital.domain.enums.AppointmentStatus.valueOf(status)));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<Map<String, Boolean>> cancel(@PathVariable Long id) {
        appointmentService.cancel(id);
        return ApiResponse.ok(Collections.singletonMap("success", true));
    }
}
