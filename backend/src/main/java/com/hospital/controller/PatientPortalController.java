package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.Appointment;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.Patient;
import com.hospital.domain.Prescription;
import com.hospital.service.PatientPortalService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 患者移动端接口：以当前登录患者身份查询「我的」数据。
 */
@Tag(name = "患者移动端", description = "患者视角：信息/预约/报告/处方/缴费")
@RestController
@RequestMapping("/api/patient-portal")
@RequiredArgsConstructor
public class PatientPortalController {

    private final PatientPortalService portalService;

    @GetMapping("/me")
    public ApiResponse<Patient> me(@RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(portalService.me(userId));
    }

    @GetMapping("/appointments")
    public ApiResponse<List<Appointment>> appointments(@RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(portalService.myAppointments(userId));
    }

    @GetMapping("/reports")
    public ApiResponse<List<ExamRequest>> reports(@RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(portalService.myReports(userId));
    }

    @GetMapping("/prescriptions")
    public ApiResponse<List<Prescription>> prescriptions(@RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(portalService.myPrescriptions(userId));
    }

    @GetMapping("/bills")
    public ApiResponse<List<ChargeItem>> bills(@RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long userId) {
        return ApiResponse.ok(portalService.myBills(userId));
    }
}
