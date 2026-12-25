package com.hospital.service;

import com.hospital.common.BusinessConflictException;
import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 6.2D 急诊床位业务服务：床位关联入观。
 *
 * <p>锁顺序固定为 {@code EmergencyVisit → EmergencyBed}，与转住院的
 * {@code V → EB → IB} 前缀一致，任何路径不得反向获取。</p>
 *
 * <p>床位占用不落库：{@code EmergencyBed.operationalStatus} 始终只保存
 * AVAILABLE / CLEANING / OUT_OF_SERVICE，OCCUPIED 仅由有效留观记录推导，
 * 并只出现在 {@link com.hospital.domain.EmergencyBedStatusLog} 的展示态字段中。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmergencyBedService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final EmergencyVisitRepository visitRepository;
    private final EmergencyBedRepository bedRepository;
    private final EmergencyObservationRepository observationRepository;
    private final PatientRepository patientRepository;
    private final EmergencyBedStateService bedStateService;

    /**
     * 统一入观业务：新 API 与旧留观入口的唯一实现。
     *
     * @param sceneBedId 三维床位锚点
     * @param visitId    真实就诊 ID
     * @param obsDiagnosis 留观诊断（旧入口允许为空，回退为就诊诊断）
     * @param obsProgress  留观病程，可选
     * @param operatorId  已认证操作人，必填
     */
    @Transactional(rollbackFor = Exception.class)
    public EmergencyObservation admitObservation(String sceneBedId,
                                                  Long visitId,
                                                  String obsDiagnosis,
                                                  String obsProgress,
                                                  Long operatorId) {
        if (operatorId == null) {
            throw new BusinessException(401, "认证上下文缺失，无法执行入观");
        }
        if (sceneBedId == null || sceneBedId.trim().isEmpty()) {
            throw new BusinessException("床位标识不能为空");
        }
        if (visitId == null) {
            throw new BusinessException("就诊ID不能为空");
        }

        // 1. 只读定位床位主键，不在此阶段加锁（锁顺序要求先 Visit 后 Bed）
        EmergencyBed bedRef = bedRepository.findBySceneBedId(sceneBedId)
                .orElseThrow(() -> new BusinessException(404, "床位不存在: " + sceneBedId));

        // 2. 锁定就诊，加锁后重新读取状态
        EmergencyVisit visit = visitRepository.lockVisit(visitId)
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));

        // 3. 患者身份以真实 Visit 为准
        Patient patient = patientRepository.findById(visit.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));

        // 4. Visit 状态前置检查
        requireAdmittableVisit(visit);

        // 5. 锁定床位，并复核 sceneBedId 映射
        EmergencyBed bed = bedRepository.lockBed(bedRef.getId())
                .orElseThrow(() -> new BusinessException(404, "床位不存在: " + sceneBedId));
        if (!sceneBedId.equals(bed.getSceneBedId())) {
            throw new BusinessConflictException("床位标识与资源映射不一致");
        }

        // 6. 运营态与占用检查
        if (bed.getOperationalStatus() != EmergencyBedOperationalStatus.AVAILABLE) {
            throw new BusinessConflictException(
                    "床位 " + bed.getBedNo() + " 当前状态为 " + bed.getOperationalStatus() + "，不可入观");
        }
        if (observationRepository.findActiveByBedId(bed.getId()).isPresent()) {
            throw new BusinessConflictException("床位 " + bed.getBedNo() + " 已被占用");
        }
        if (observationRepository.findActiveByVisitId(visit.getId()).isPresent()) {
            throw new BusinessConflictException("该就诊已有有效留观记录");
        }

        // 7. 创建留观记录
        EmergencyObservation observation = new EmergencyObservation();
        observation.setObsNo(generateObsNo());
        observation.setVisitId(visit.getId());
        observation.setPatientId(patient.getId());
        observation.setBedId(bed.getId());
        observation.setBedNo(bed.getBedNo());
        observation.setObsDiagnosis(resolveDiagnosis(obsDiagnosis, visit));
        observation.setObsProgress(obsProgress);
        observation.setStatus(ObservationStatus.OBSERVING);
        observation.setDemoData(isDemoPatient(patient));
        observation.markActive();
        EmergencyObservation saved = observationRepository.save(observation);

        // 8. 更新就诊状态
        visit.setStatus(EmergencyVisitStatus.OBSERVING);
        visit.setOutcome(VisitOutcome.OBSERVATION);
        visitRepository.save(visit);

        // 9. 同事务写床位状态日志（OCCUPIED 只出现在日志展示态）
        bedStateService.recordTransition(bed,
                EmergencyBedEventType.ASSIGNED,
                EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OCCUPIED,
                saved.getId(), null, operatorId);

        saved.setPatientName(patient.getName());
        log.info("入观成功: obsNo={}, visitId={}, bedNo={}, operatorId={}",
                saved.getObsNo(), visit.getId(), bed.getBedNo(), operatorId);
        return saved;
    }

    private void requireAdmittableVisit(EmergencyVisit visit) {
        EmergencyVisitStatus status = visit.getStatus();
        if (status == EmergencyVisitStatus.COMPLETED) {
            throw new BusinessConflictException("就诊已结束，不可入观");
        }
        if (status == EmergencyVisitStatus.OBSERVING) {
            throw new BusinessConflictException("就诊已处于留观中");
        }
        if (status != EmergencyVisitStatus.WAITING
                && status != EmergencyVisitStatus.IN_TREATMENT
                && status != EmergencyVisitStatus.RESCUING) {
            throw new BusinessConflictException("当前就诊状态不允许入观: " + status);
        }
    }

    private String resolveDiagnosis(String obsDiagnosis, EmergencyVisit visit) {
        if (obsDiagnosis != null && !obsDiagnosis.trim().isEmpty()) {
            return obsDiagnosis;
        }
        if (visit.getDiagnosis() != null && !visit.getDiagnosis().trim().isEmpty()) {
            return visit.getDiagnosis();
        }
        return "留观收入";
    }

    /**
     * 演示数据判定完全在服务端完成：仅当真实患者证件号以 DEMO 开头时，
     * 新留观记录才标记为演示数据，与 v1.3 隐私口径一致。
     */
    private boolean isDemoPatient(Patient patient) {
        return patient.getIdCard() != null && patient.getIdCard().startsWith("DEMO");
    }

    private String generateObsNo() {
        return "OBS" + LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
