package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.config.AuthInterceptor;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyRescue;
import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.dto.ObservationRequest;
import com.hospital.dto.RescueRequest;
import com.hospital.service.EmergencyRescueService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 急诊抢救与留观接口。
 */
@Tag(name = "急诊抢救/留观", description = "抢救记录与留观管理")
@RestController
@RequestMapping("/api/emergency")
@RequiredArgsConstructor
public class EmergencyRescueController {

    private final EmergencyRescueService rescueService;

    // ---------- 抢救 ----------

    /** 发起抢救。 */
    @PostMapping("/rescue")
    public ApiResponse<EmergencyRescue> startRescue(@Valid @RequestBody RescueRequest req) {
        return ApiResponse.ok(rescueService.startRescue(req));
    }

    /** 结束抢救。 */
    @PostMapping("/rescue/{id}/complete")
    public ApiResponse<EmergencyRescue> completeRescue(@PathVariable Long id,
                                                       @Valid @RequestBody RescueRequest req) {
        return ApiResponse.ok(rescueService.completeRescue(id, req));
    }

    /** 抢救中列表（抢救室看板）。 */
    @GetMapping("/rescue/ongoing")
    public ApiResponse<List<EmergencyRescue>> listOngoing() {
        return ApiResponse.ok(rescueService.listOngoing());
    }

    @GetMapping("/rescue/visit/{visitId}")
    public ApiResponse<List<EmergencyRescue>> byVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(rescueService.listByVisit(visitId));
    }

    // ---------- 绿色通道 ----------

    /** 绿色通道监控列表（所有有绿色通道的抢救记录）。 */
    @GetMapping("/green-channel/all")
    public ApiResponse<List<EmergencyRescue>> listChannel() {
        return ApiResponse.ok(rescueService.listChannelRescues());
    }

    /** 按就诊绿色通道抢救记录。 */
    @GetMapping("/green-channel/visit/{visitId}")
    public ApiResponse<EmergencyRescue> channelByVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(rescueService.findChannelRescueByVisit(visitId));
    }

    /** 记录绿色通道时间节点（query parameter 方便前端和冒烟测试）。 */
    @PostMapping("/rescue/{rescueId}/node")
    public ApiResponse<EmergencyRescue> recordNode(@PathVariable Long rescueId,
                                                   @RequestParam String node,
                                                   @RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime when) {
        return ApiResponse.ok(rescueService.recordNode(rescueId, node, when));
    }

    /** 手动激活绿色通道。 */
    @PostMapping("/rescue/{rescueId}/activate-channel")
    public ApiResponse<EmergencyRescue> activateChannel(@PathVariable Long rescueId,
                                                        @RequestParam GreenChannel channel) {
        return ApiResponse.ok(rescueService.activateChannel(rescueId, channel));
    }

    @Data
    public static class NodeRequest {
        /** 节点键: ecg / troponin / thrombolysis / cath_lab / ct / rtpa / thrombectomy */
        private String node;
        /** 时间（ISO-8601，可选；默认 now） */
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime when;
    }

    // ---------- 留观 ----------

    /** 收住留观（兼容旧路由，内部委托 6.2D 床位关联入观业务）。 */
    @PostMapping("/observation")
    public ApiResponse<EmergencyObservation> admit(@Valid @RequestBody ObservationRequest req,
                                                   @RequestAttribute(AuthInterceptor.ATTR_USER_ID) Long operatorId) {
        return ApiResponse.ok(rescueService.admit(req, operatorId));
    }

    /** 更新留观病程。 */
    @PostMapping("/observation/{id}/progress")
    public ApiResponse<EmergencyObservation> updateProgress(@PathVariable Long id,
                                                            @RequestParam String progress) {
        return ApiResponse.ok(rescueService.updateProgress(id, progress));
    }

    /** 出观。 */
    @PostMapping("/observation/{id}/discharge")
    public ApiResponse<EmergencyObservation> discharge(@PathVariable Long id,
                                                       @RequestParam ObservationStatus destination,
                                                       @RequestParam(required = false) String note) {
        return ApiResponse.ok(rescueService.discharge(id, destination, note));
    }

    /** 在观患者列表。 */
    @GetMapping("/observation/ongoing")
    public ApiResponse<List<EmergencyObservation>> listOngoingObservations() {
        return ApiResponse.ok(rescueService.listOngoingObservations());
    }

    @GetMapping("/observation/visit/{visitId}")
    public ApiResponse<List<EmergencyObservation>> obsByVisit(@PathVariable Long visitId) {
        return ApiResponse.ok(rescueService.listByVisitObservations(visitId));
    }
}
