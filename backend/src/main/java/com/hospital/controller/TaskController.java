package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.HospitalTask;
import com.hospital.service.TaskService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 医院统一任务中心：任务列表 + 派单→开始→完成→关闭闭环。
 */
@Tag(name = "医院统一任务中心", description = "全院任务派单与闭环处理")
@RestController
@RequestMapping("/api/hospital/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping
    public ApiResponse<List<HospitalTask>> list() {
        return ApiResponse.ok(taskService.list());
    }

    @GetMapping("/count")
    public ApiResponse<Map<String, Long>> count() {
        Map<String, Long> m = new HashMap<>();
        m.put("pending", taskService.countPending());
        return ApiResponse.ok(m);
    }

    /** 派单（待派单 → 已派单） */
    @PostMapping("/{id}/assign")
    public ApiResponse<HospitalTask> assign(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String assignee = body == null ? null : body.get("assignee");
        return ApiResponse.ok(taskService.assign(id, assignee));
    }

    /** 开始处理（已派单 → 处理中） */
    @PostMapping("/{id}/start")
    public ApiResponse<HospitalTask> start(@PathVariable Long id) {
        return ApiResponse.ok(taskService.start(id));
    }

    /** 完成（处理中 → 已完成） */
    @PostMapping("/{id}/complete")
    public ApiResponse<HospitalTask> complete(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String note = body == null ? null : body.get("note");
        return ApiResponse.ok(taskService.complete(id, note));
    }

    /** 关闭（已完成 → 已关闭），并同步关闭来源告警 */
    @PostMapping("/{id}/close")
    public ApiResponse<HospitalTask> close(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? null : body.get("reason");
        return ApiResponse.ok(taskService.close(id, reason));
    }
}
