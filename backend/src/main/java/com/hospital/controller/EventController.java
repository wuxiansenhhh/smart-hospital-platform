package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.HospitalEvent;
import com.hospital.service.EventService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 医院事件中心：统一事件流 + 患者事件时间线。
 */
@Tag(name = "医院事件中心", description = "全院业务事件流")
@RestController
@RequestMapping("/api/hospital")
@RequiredArgsConstructor
public class EventController {

    private final EventService eventService;

    @GetMapping("/events")
    public ApiResponse<List<HospitalEvent>> list() {
        return ApiResponse.ok(eventService.list());
    }

    @GetMapping("/events/patient/{patientId}")
    public ApiResponse<List<HospitalEvent>> byPatient(@PathVariable Long patientId) {
        return ApiResponse.ok(eventService.byPatient(patientId));
    }
}
