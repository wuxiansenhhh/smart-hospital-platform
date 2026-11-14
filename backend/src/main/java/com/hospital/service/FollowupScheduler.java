package com.hospital.service;

import com.hospital.domain.FollowupTask;
import com.hospital.repository.FollowupTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 随访任务调度器：每分钟扫一次到期的 PENDING 任务并"发送"消息（模拟）。
 *
 * <p>生产环境可替换为 XXL-Job / 定时消息队列 + 真实短信/IM 推送。
 * H2 重启后 PENDING 任务仍在，重启后自动继续执行。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FollowupScheduler {

    private final FollowupTaskRepository followupRepo;

    /** 每分钟扫描到期 PENDING 任务，标记为已执行（模拟消息发送） */
    @Scheduled(cron = "0 * * * * ?")
    public void executePendingFollowups() {
        LocalDateTime now = LocalDateTime.now();
        List<FollowupTask> dueTasks = followupRepo.findByStatusAndScheduledTimeBefore("PENDING", now);
        if (dueTasks.isEmpty()) return;

        log.info("📨 到期随访任务 {} 条，开始发送...", dueTasks.size());
        int success = 0;
        int fail = 0;
        for (FollowupTask task : dueTasks) {
            try {
                // 此处模拟发送：真实场景集成阿里云短信 / 微信模板消息
                // System.out.println("📨 发送给患者 " + task.getPatientId() + ": " + task.getTaskContent());
                task.setStatus("EXECUTED");
                task.setExecutedAt(now);
                followupRepo.save(task);
                success++;
            } catch (Exception e) {
                log.error("发送随访任务失败 taskId={}: {}", task.getId(), e.getMessage());
                task.setStatus("FAILED");
                followupRepo.save(task);
                fail++;
            }
        }
        log.info("✅ 随访任务发送完成: success={}, fail={}", success, fail);
    }

    /** 每 10 分钟扫描一次异常预警，打印汇总（便于在后端日志里观察） */
    @Scheduled(cron = "0 */10 * * * ?")
    public void alertSummary() {
        long count = followupRepo.countByIsAbnormalTrue();
        if (count > 0) {
            log.warn("🚨 当前未处理的随访异常预警: {} 条，请医生关注！", count);
        }
    }
}
