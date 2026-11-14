package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.Schedule;
import com.hospital.domain.enums.Role;
import com.hospital.dto.UserVO;
import com.hospital.service.AdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 系统管理接口（ADMIN）：用户 / 科室 / 医生 / 排班。
 */
@Tag(name = "系统管理", description = "用户/科室/医生/排班管理")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    // ---------- 用户 ----------

    @GetMapping("/users")
    public ApiResponse<List<UserVO>> listUsers() {
        return ApiResponse.ok(adminService.listUsers());
    }

    @Data
    public static class CreateUserRequest {
        private String username;
        private String name;
        private Role role;
        private Long doctorId;
        private String password;
    }

    @PostMapping("/users")
    public ApiResponse<UserVO> createUser(@RequestBody CreateUserRequest req) {
        return ApiResponse.ok(adminService.createUser(req.getUsername(), req.getName(),
                req.getRole(), req.getDoctorId(), req.getPassword()));
    }

    @PostMapping("/users/{id}/toggle")
    public ApiResponse<UserVO> toggleUser(@PathVariable Long id) {
        return ApiResponse.ok(adminService.toggleUser(id));
    }

    @PostMapping("/users/{id}/reset-password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id) {
        adminService.resetPassword(id);
        return ApiResponse.ok(null);
    }

    // ---------- 科室 ----------

    @GetMapping("/departments")
    public ApiResponse<List<Department>> listDepartments() {
        return ApiResponse.ok(adminService.listAllDepartments());
    }

    @Data
    public static class CreateDepartmentRequest {
        private String code;
        private String name;
        private String category;
        private String location;
        private String intro;
    }

    @PostMapping("/departments")
    public ApiResponse<Department> createDepartment(@RequestBody CreateDepartmentRequest req) {
        return ApiResponse.ok(adminService.createDepartment(req.getCode(), req.getName(),
                req.getCategory(), req.getLocation(), req.getIntro()));
    }

    @PostMapping("/departments/{id}/toggle")
    public ApiResponse<Department> toggleDepartment(@PathVariable Long id) {
        return ApiResponse.ok(adminService.toggleDepartment(id));
    }

    // ---------- 医生 ----------

    @GetMapping("/doctors")
    public ApiResponse<List<Doctor>> listDoctors() {
        return ApiResponse.ok(adminService.listAllDoctors());
    }

    @Data
    public static class CreateDoctorRequest {
        private Long deptId;
        private String name;
        private String title;
        private Integer gender;
        private String intro;
    }

    @PostMapping("/doctors")
    public ApiResponse<Doctor> createDoctor(@RequestBody CreateDoctorRequest req) {
        return ApiResponse.ok(adminService.createDoctor(req.getDeptId(), req.getName(),
                req.getTitle(), req.getGender(), req.getIntro()));
    }

    // ---------- 排班 ----------

    @Data
    public static class GenerateScheduleRequest {
        private Long doctorId;
        private Integer days = 7;
        private Integer quota = 20;
        private BigDecimal fee;
    }

    @PostMapping("/schedules/generate")
    public ApiResponse<Integer> generateSchedules(@RequestBody GenerateScheduleRequest req) {
        int created = adminService.generateSchedules(req.getDoctorId(),
                req.getDays() == null ? 7 : req.getDays(),
                req.getQuota() == null ? 20 : req.getQuota(),
                req.getFee());
        return ApiResponse.ok(created);
    }

    @GetMapping("/schedules")
    public ApiResponse<List<Schedule>> listSchedules(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(adminService.listSchedulesByDate(date == null ? LocalDate.now() : date));
    }
}
