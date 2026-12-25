package com.hospital.service;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyBedStatusLog;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 急诊床位状态变更基础设施。
 *
 * <p>统一维护 {@code operational_status / status_reason / status_changed_at}，
 * 并在同一事务内写入 {@link EmergencyBedStatusLog}。
 * 是否允许某次转换由调用方在持有床位锁后判断；本类只负责：
 * 事件与 from/to 的一致性、OCCUPIED 不落库、日志字段完整、操作人必填。</p>
 *
 * <p>本方法使用 {@code Propagation.MANDATORY}：必须由最外层业务事务调用，
 * 不自开事务、不使用 REQUIRES_NEW，保证床位更新与日志同生共死。</p>
 */
@Slf4j
@Service
public class EmergencyBedStateService {

    private static final int MAX_REASON_LENGTH = 255;

    private final EmergencyBedRepository bedRepository;
    private final EmergencyBedStatusLogRepository logRepository;
    private final Clock clock;

    @Autowired
    public EmergencyBedStateService(Environment environment,
                                    EmergencyBedRepository bedRepository,
                                    EmergencyBedStatusLogRepository logRepository) {
        this(bedRepository, logRepository,
                Clock.system(ZoneId.of(environment.getProperty("app.demo-data.zone", "Asia/Shanghai"))));
    }

    /** 包级私有构造器：仅供测试注入固定 Clock。 */
    EmergencyBedStateService(EmergencyBedRepository bedRepository,
                             EmergencyBedStatusLogRepository logRepository,
                             Clock clock) {
        this.bedRepository = bedRepository;
        this.logRepository = logRepository;
        this.clock = clock;
    }

    /**
     * 应用一次床位状态事件：更新床位运营态并写入日志。
     *
     * @param bed                     已锁定（或即将在本事务内被锁定）的急诊床位
     * @param eventType               事件类型
     * @param targetOperationalStatus 目标运营态，只能是 AVAILABLE / CLEANING / OUT_OF_SERVICE
     * @param fromStatus              日志展示态起始值（可含 OCCUPIED）
     * @param toStatus                日志展示态目标值（可含 OCCUPIED）
     * @param observationId           ASSIGNED / RELEASED 必填，其余事件必须为空
     * @param reason                  事件原因；停用必填，清洁完成 / 恢复必须为空
     * @param operatorId              已认证操作人 ID，必填
     * @return 已写入的状态日志
     */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public EmergencyBedStatusLog recordTransition(EmergencyBed bed,
                                                  EmergencyBedEventType eventType,
                                                  EmergencyBedOperationalStatus targetOperationalStatus,
                                                  EmergencyBedDisplayStatus fromStatus,
                                                  EmergencyBedDisplayStatus toStatus,
                                                  Long observationId,
                                                  String reason,
                                                  Long operatorId) {
        if (bed == null || bed.getId() == null) {
            throw new IllegalArgumentException("床位不存在或尚未持久化");
        }
        if (eventType == null || targetOperationalStatus == null || fromStatus == null || toStatus == null) {
            throw new IllegalArgumentException("床位状态事件参数不完整");
        }
        if (operatorId == null) {
            throw new IllegalArgumentException("缺少已认证操作人 operatorId");
        }
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("状态原因不能超过 " + MAX_REASON_LENGTH + " 字符");
        }

        EmergencyBedOperationalStatus current = bed.getOperationalStatus();
        validateTransition(eventType, current, targetOperationalStatus, fromStatus, toStatus, observationId, reason);

        LocalDateTime now = LocalDateTime.now(clock);
        bed.setOperationalStatus(targetOperationalStatus);
        // ASSIGNED 只改变展示态（OCCUPIED 由留观推导），不写 status_reason
        bed.setStatusReason(eventType == EmergencyBedEventType.ASSIGNED ? null : reason);
        bed.setStatusChangedAt(now);
        bedRepository.save(bed);

        EmergencyBedStatusLog statusLog = new EmergencyBedStatusLog();
        statusLog.setBedId(bed.getId());
        statusLog.setSceneBedId(bed.getSceneBedId());
        statusLog.setEventType(eventType);
        statusLog.setFromStatus(fromStatus);
        statusLog.setToStatus(toStatus);
        statusLog.setObservationId(observationId);
        statusLog.setReason(reason);
        statusLog.setOperatorId(operatorId);
        statusLog.setChangedAt(now);
        EmergencyBedStatusLog saved = logRepository.save(statusLog);

        log.info("床位状态事件: bedNo={}, event={}, {} -> {}, observationId={}, operatorId={}",
                bed.getBedNo(), eventType, fromStatus, toStatus, observationId, operatorId);
        return saved;
    }

    private void validateTransition(EmergencyBedEventType eventType,
                                    EmergencyBedOperationalStatus current,
                                    EmergencyBedOperationalStatus target,
                                    EmergencyBedDisplayStatus from,
                                    EmergencyBedDisplayStatus to,
                                    Long observationId,
                                    String reason) {
        switch (eventType) {
            case ASSIGNED:
                require(target == EmergencyBedOperationalStatus.AVAILABLE,
                        "ASSIGNED 不得改变运营态：OCCUPIED 由留观记录推导");
                require(current == EmergencyBedOperationalStatus.AVAILABLE,
                        "只有 AVAILABLE 床位可以分配");
                require(from == EmergencyBedDisplayStatus.AVAILABLE && to == EmergencyBedDisplayStatus.OCCUPIED,
                        "ASSIGNED 必须是 AVAILABLE → OCCUPIED");
                require(observationId != null, "ASSIGNED 必须关联 observationId");
                break;
            case RELEASED:
                require(target == EmergencyBedOperationalStatus.CLEANING,
                        "RELEASED 后床位必须进入 CLEANING");
                require(current == EmergencyBedOperationalStatus.AVAILABLE,
                        "RELEASED 前床位运营态必须为 AVAILABLE（占用由留观推导）");
                require(from == EmergencyBedDisplayStatus.OCCUPIED && to == EmergencyBedDisplayStatus.CLEANING,
                        "RELEASED 必须是 OCCUPIED → CLEANING");
                require(observationId != null, "RELEASED 必须关联 observationId");
                break;
            case CLEANING_COMPLETED:
                require(target == EmergencyBedOperationalStatus.AVAILABLE,
                        "清洁完成必须回到 AVAILABLE");
                require(current == EmergencyBedOperationalStatus.CLEANING,
                        "只有 CLEANING 床位可以完成清洁");
                require(from == EmergencyBedDisplayStatus.CLEANING && to == EmergencyBedDisplayStatus.AVAILABLE,
                        "CLEANING_COMPLETED 必须是 CLEANING → AVAILABLE");
                require(observationId == null, "CLEANING_COMPLETED 不得关联 observationId");
                require(reason == null, "CLEANING_COMPLETED 不得写入原因");
                break;
            case OUT_OF_SERVICE:
                require(target == EmergencyBedOperationalStatus.OUT_OF_SERVICE,
                        "停用事件目标态必须为 OUT_OF_SERVICE");
                require(current == EmergencyBedOperationalStatus.AVAILABLE,
                        "只有 AVAILABLE 床位可以停用（CLEANING 需先完成清洁）");
                require(from == EmergencyBedDisplayStatus.AVAILABLE && to == EmergencyBedDisplayStatus.OUT_OF_SERVICE,
                        "OUT_OF_SERVICE 必须是 AVAILABLE → OUT_OF_SERVICE");
                require(observationId == null, "OUT_OF_SERVICE 不得关联 observationId");
                require(reason != null && !reason.trim().isEmpty(), "停用必须填写原因");
                break;
            case RESTORED:
                require(target == EmergencyBedOperationalStatus.AVAILABLE,
                        "恢复后床位必须为 AVAILABLE");
                require(current == EmergencyBedOperationalStatus.OUT_OF_SERVICE,
                        "只有 OUT_OF_SERVICE 床位可以恢复");
                require(from == EmergencyBedDisplayStatus.OUT_OF_SERVICE && to == EmergencyBedDisplayStatus.AVAILABLE,
                        "RESTORED 必须是 OUT_OF_SERVICE → AVAILABLE");
                require(observationId == null, "RESTORED 不得关联 observationId");
                break;
            default:
                throw new IllegalArgumentException("不支持的事件类型: " + eventType);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
