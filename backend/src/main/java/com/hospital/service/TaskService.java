package com.hospital.service;

import com.hospital.domain.HospitalAlert;
import com.hospital.domain.HospitalTask;
import com.hospital.domain.enums.AlertLevel;
import com.hospital.domain.enums.AlertStatus;
import com.hospital.domain.enums.TaskStatus;
import com.hospital.repository.HospitalAlertRepository;
import com.hospital.repository.HospitalTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 医院统一任务中心：从待处理告警幂等派生任务，支持派单→开始→完成→关闭闭环；
 * 关闭任务时同步关闭来源告警，形成"告警产生任务，任务闭环回写告警"的联动。
 */
@Service
@RequiredArgsConstructor
public class TaskService {

    private final HospitalTaskRepository taskRepository;
    private final HospitalAlertRepository alertRepository;
    private final AlertService alertService;

    private static final Map<String, String> TYPE_LABEL = new HashMap<>();

    static {
        TYPE_LABEL.put("clinical", "临床处置");
        TYPE_LABEL.put("equipment", "设备维修");
        TYPE_LABEL.put("bed", "床位调度");
        TYPE_LABEL.put("emergency", "应急响应");
        TYPE_LABEL.put("fire", "消防处置");
        TYPE_LABEL.put("security", "安防处置");
        TYPE_LABEL.put("energy", "能源处置");
        TYPE_LABEL.put("logistics", "物流调度");
        TYPE_LABEL.put("drug", "药品处置");
        TYPE_LABEL.put("facility", "后勤维修");
    }

    /** 任务列表（先同步派生，再按时间倒序返回）。 */
    @Transactional
    public List<HospitalTask> list() {
        syncFromAlerts();
        return taskRepository.findAllByOrderByCreatedAtDesc();
    }

    /** 待办任务数（行动指挥用）。 */
    @Transactional
    public long countPending() {
        syncFromAlerts();
        long open = taskRepository.findByStatusOrderByCreatedAtDesc(TaskStatus.PENDING).size();
        open += taskRepository.findByStatusOrderByCreatedAtDesc(TaskStatus.ASSIGNED).size();
        open += taskRepository.findByStatusOrderByCreatedAtDesc(TaskStatus.PROCESSING).size();
        return open;
    }

    /** 派单（待派单 → 已派单）。 */
    @Transactional
    public HospitalTask assign(Long id, String assignee) {
        HospitalTask t = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("任务不存在"));
        if (t.getStatus() == TaskStatus.PENDING) {
            t.setStatus(TaskStatus.ASSIGNED);
            t.setAssignee(assignee);
            t.setAssignedAt(LocalDateTime.now());
        }
        return t;
    }

    /** 开始处理（已派单 → 处理中）。 */
    @Transactional
    public HospitalTask start(Long id) {
        HospitalTask t = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("任务不存在"));
        if (t.getStatus() == TaskStatus.ASSIGNED) {
            t.setStatus(TaskStatus.PROCESSING);
            t.setStartedAt(LocalDateTime.now());
        }
        return t;
    }

    /** 完成（处理中 → 已完成）。 */
    @Transactional
    public HospitalTask complete(Long id, String note) {
        HospitalTask t = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("任务不存在"));
        if (t.getStatus() == TaskStatus.PROCESSING) {
            t.setStatus(TaskStatus.COMPLETED);
            t.setCompletedAt(LocalDateTime.now());
            t.setCloseReason(note);
        }
        return t;
    }

    /** 关闭（已完成 → 已关闭），并同步关闭来源告警。 */
    @Transactional
    public HospitalTask close(Long id, String reason) {
        HospitalTask t = taskRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("任务不存在"));
        if (t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.PROCESSING) {
            t.setStatus(TaskStatus.CLOSED);
            t.setClosedAt(LocalDateTime.now());
            if (reason != null && !reason.trim().isEmpty()) {
                t.setCloseReason(reason);
            }
            closeSourceAlert(t.getSourceAlertNo());
        }
        return t;
    }

    /** 关闭来源告警（任务闭环回写告警闭环）。 */
    private void closeSourceAlert(String alertNo) {
        if (alertNo == null) {
            return;
        }
        alertRepository.findByAlertNo(alertNo).ifPresent(a -> {
            if (a.getStatus() != AlertStatus.CLOSED) {
                a.setStatus(AlertStatus.CLOSED);
                a.setHandleNote("关联任务已关闭");
                a.setResolvedAt(LocalDateTime.now());
            }
        });
    }

    // ============================================================
    // 从待处理告警幂等派生任务（taskNo = TASK-<alertNo> 唯一）
    // ============================================================
    private void syncFromAlerts() {
        // 先确保告警已从业务数据同步出来，任务派生依赖待处理告警
        alertService.list();
        for (HospitalAlert a : alertRepository.findByStatusOrderByCreatedAtDesc(AlertStatus.PENDING)) {
            String taskNo = "TASK-" + a.getAlertNo();
            if (taskRepository.findByTaskNo(taskNo).isPresent()) {
                continue;
            }
            HospitalTask t = new HospitalTask();
            t.setTaskNo(taskNo);
            t.setType(a.getType());
            t.setTitle(labelOf(a.getType()) + "：" + a.getMessage());
            t.setDescription(a.getMessage());
            t.setPriority(priorityOf(a.getLevel()));
            t.setStatus(TaskStatus.PENDING);
            t.setSourceAlertNo(a.getAlertNo());
            t.setBuildingId(a.getBuildingId());
            t.setFloor(a.getFloor());
            t.setLocation(a.getLocation());
            t.setTargetEntityId(a.getTargetEntityId());
            t.setCreatedBy("系统自动派单");
            taskRepository.save(t);
        }
    }

    private String labelOf(String type) {
        return TYPE_LABEL.getOrDefault(type, "通用处置");
    }

    private String priorityOf(AlertLevel level) {
        if (level == AlertLevel.CRITICAL) return "P1";
        if (level == AlertLevel.MAJOR) return "P2";
        return "P3";
    }
}
