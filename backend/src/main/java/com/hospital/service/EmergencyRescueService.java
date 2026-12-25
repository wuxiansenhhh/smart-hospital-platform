package com.hospital.service;

import com.hospital.common.BusinessConflictException;
import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyRescue;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.RescueStatus;
import com.hospital.dto.ObservationRequest;
import com.hospital.dto.RescueRequest;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyRescueRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 急诊抢救与留观服务。
 */
@Service
@RequiredArgsConstructor
public class EmergencyRescueService {

    private final EmergencyRescueRepository rescueRepository;
    private final EmergencyObservationRepository obsRepository;
    private final EmergencyTriageRepository triageRepository;
    private final EmergencyVisitRepository visitRepository;
    private final PatientRepository patientRepository;
    private final EmergencyBedRepository bedRepository;
    private final EmergencyBedService emergencyBedService;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    // ---------- 抢救 ----------

    /** 发起抢救（I 级自动触发，或医生手动发起）。 */
    @Transactional
    public EmergencyRescue startRescue(RescueRequest req) {
        // 锁顺序：EmergencyVisit 先于任何床位操作
        EmergencyVisit visit = visitRepository.lockVisit(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));
        if (visit.getStatus() == EmergencyVisitStatus.COMPLETED) {
            throw new BusinessConflictException("就诊已结束，不可发起抢救");
        }
        if (visit.getStatus() == EmergencyVisitStatus.OBSERVING) {
            throw new BusinessConflictException("就诊处于留观中，不可覆盖为抢救状态");
        }
        Patient patient = patientRepository.findById(visit.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));

        EmergencyRescue rescue = new EmergencyRescue();
        rescue.setRescueNo(generateNo("RSC"));
        rescue.setVisitId(visit.getId());
        rescue.setPatientId(patient.getId());
        rescue.setLeadDoctor(req.getLeadDoctor());
        rescue.setAnesthesiologist(req.getAnesthesiologist());
        rescue.setNurses(req.getNurses());
        rescue.setRescueDiagnosis(req.getRescueDiagnosis());
        rescue.setRescueProcess(req.getRescueProcess());
        rescue.setMedications(req.getMedications());
        rescue.setOutcome(req.getOutcome());
        rescue.setStatus(RescueStatus.ONGOING);
        // 继承分诊记录关联的绿色通道类型
        GreenChannel channel = GreenChannel.NONE;
        if (visit.getTriageId() != null) {
            EmergencyTriage tr = triageRepository.findById(visit.getTriageId()).orElse(null);
            if (tr != null && tr.getGreenChannel() != null) {
                channel = tr.getGreenChannel();
            }
        }
        rescue.setGreenChannel(channel);
        if (channel != GreenChannel.NONE) {
            rescue.setChannelActivated(LocalDateTime.now());
        }
        EmergencyRescue saved = rescueRepository.save(rescue);

        // 就诊状态切换为抢救中
        visit.setStatus(EmergencyVisitStatus.RESCUING);
        visitRepository.save(visit);

        saved.setPatientName(patient.getName());
        return saved;
    }

    /** 结束抢救（计算时长，更新状态）。 */
    @Transactional
    public EmergencyRescue completeRescue(Long rescueId, RescueRequest req) {
        EmergencyRescue rescue = rescueRepository.findById(rescueId)
                .orElseThrow(() -> new BusinessException(404, "抢救记录不存在"));
        if (rescue.getStatus() == RescueStatus.COMPLETED) {
            throw new BusinessException("抢救已结束");
        }
        if (req.getLeadDoctor() != null) rescue.setLeadDoctor(req.getLeadDoctor());
        if (req.getAnesthesiologist() != null) rescue.setAnesthesiologist(req.getAnesthesiologist());
        if (req.getNurses() != null) rescue.setNurses(req.getNurses());
        if (req.getRescueDiagnosis() != null) rescue.setRescueDiagnosis(req.getRescueDiagnosis());
        if (req.getRescueProcess() != null) rescue.setRescueProcess(req.getRescueProcess());
        if (req.getMedications() != null) rescue.setMedications(req.getMedications());
        if (req.getOutcome() != null) rescue.setOutcome(req.getOutcome());
        rescue.setEndTime(LocalDateTime.now());
        rescue.setDuration((int) Duration.between(rescue.getStartTime(), rescue.getEndTime()).toMinutes());
        rescue.setStatus(RescueStatus.COMPLETED);
        return fillNames(rescueRepository.save(rescue));
    }

    /** 抢救中列表（急诊抢救室看板）。 */
    @Transactional(readOnly = true)
    public List<EmergencyRescue> listOngoing() {
        return rescueRepository.findByStatusOrderByStartTimeDesc(RescueStatus.ONGOING).stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EmergencyRescue> listByVisit(Long visitId) {
        return rescueRepository.findByVisitIdOrderByStartTimeDesc(visitId).stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    // ---------- 绿色通道时间节点 ----------

    /** 绿色通道节点键 → 字段名映射。 */
    public static final java.util.Map<String, String> NODE_FIELDS = new java.util.HashMap<>();
    static {
        NODE_FIELDS.put("ecg", "ecgTime");
        NODE_FIELDS.put("troponin", "troponinTime");
        NODE_FIELDS.put("thrombolysis", "thrombolysisTime");
        NODE_FIELDS.put("cath_lab", "cathLabTime");
        NODE_FIELDS.put("ct", "ctTime");
        NODE_FIELDS.put("rtpa", "rtpaTime");
        NODE_FIELDS.put("thrombectomy", "thrombectomyTime");
    }

    /** 记录绿色通道时间节点（now 或指定时间）。 */
    @Transactional
    public EmergencyRescue recordNode(Long rescueId, String node, LocalDateTime when) {
        EmergencyRescue rescue = rescueRepository.findById(rescueId)
                .orElseThrow(() -> new BusinessException(404, "抢救记录不存在"));
        String field = NODE_FIELDS.get(node);
        if (field == null) {
            throw new BusinessException("未知节点：" + node + "；支持: " + NODE_FIELDS.keySet());
        }
        LocalDateTime time = when != null ? when : LocalDateTime.now();
        try {
            java.lang.reflect.Method setter = EmergencyRescue.class.getMethod(
                    "set" + Character.toUpperCase(field.charAt(0)) + field.substring(1),
                    LocalDateTime.class);
            setter.invoke(rescue, time);
        } catch (Exception e) {
            throw new BusinessException("字段写入失败: " + e.getMessage());
        }
        return fillNames(rescueRepository.save(rescue));
    }

    /** 激活绿色通道（医生对非绿色通道患者手动启动）。 */
    @Transactional
    public EmergencyRescue activateChannel(Long rescueId, GreenChannel channel) {
        EmergencyRescue rescue = rescueRepository.findById(rescueId)
                .orElseThrow(() -> new BusinessException(404, "抢救记录不存在"));
        rescue.setGreenChannel(channel);
        rescue.setChannelActivated(LocalDateTime.now());
        return fillNames(rescueRepository.save(rescue));
    }

    /** 绿色通道监控看板查询（所有有绿色通道的抢救，含历史）。 */
    @Transactional(readOnly = true)
    public List<EmergencyRescue> listChannelRescues() {
        return rescueRepository.findAll().stream()
                .filter(r -> r.getGreenChannel() != null && r.getGreenChannel() != GreenChannel.NONE)
                .sorted((a, b) -> b.getStartTime().compareTo(a.getStartTime()))
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 按就诊查绿色通道抢救记录（节点在 rescue 上）。 */
    @Transactional(readOnly = true)
    public EmergencyRescue findChannelRescueByVisit(Long visitId) {
        return rescueRepository.findByVisitIdOrderByStartTimeDesc(visitId).stream()
                .filter(r -> r.getGreenChannel() != null && r.getGreenChannel() != GreenChannel.NONE)
                .findFirst()
                .map(this::fillNames)
                .orElse(null);
    }

    // ---------- 留观 ----------

    /**
     * 旧留观入口兼容适配器。
     *
     * <p>保留原 DTO 与路由，但不再直接保存 Observation：按 bedNo 定位已登记床位，
     * 再委托 {@link EmergencyBedService#admitObservation} 完成统一的锁、
     * 状态校验、占用推导与状态日志。床位不存在时直接拒绝，不允许无床位留观。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public EmergencyObservation admit(ObservationRequest req, Long operatorId) {
        if (req.getBedNo() == null || req.getBedNo().trim().isEmpty()) {
            throw new BusinessException("留观必须指定已登记床位号");
        }
        EmergencyBed bed = bedRepository.findByBedNo(req.getBedNo().trim())
                .orElseThrow(() -> new BusinessException("床位号 " + req.getBedNo() + " 未登记，不能收住留观"));
        return emergencyBedService.admitObservation(bed.getSceneBedId(), req.getVisitId(),
                req.getObsDiagnosis(), req.getObsProgress(), operatorId);
    }

    /** 更新留观病程。 */
    @Transactional
    public EmergencyObservation updateProgress(Long obsId, String progress) {
        EmergencyObservation obs = obsRepository.findById(obsId)
                .orElseThrow(() -> new BusinessException(404, "留观记录不存在"));
        if (obs.getStatus() != ObservationStatus.OBSERVING) {
            throw new BusinessException("留观已结束，不可更新病程");
        }
        String existing = obs.getObsProgress() == null ? "" : obs.getObsProgress();
        String time = LocalDateTime.now().toLocalTime().toString().substring(0, 5);
        obs.setObsProgress((existing.isEmpty() ? "" : existing + "\n") + "[" + time + "] " + progress);
        return fillNames(obsRepository.save(obs));
    }

    /** 出观（回家/转住院）。 */
    @Transactional
    public EmergencyObservation discharge(Long obsId, ObservationStatus dest, String destination) {
        EmergencyObservation obs = obsRepository.findById(obsId)
                .orElseThrow(() -> new BusinessException(404, "留观记录不存在"));
        obs.setDischargeTime(LocalDateTime.now());
        obs.setStatus(dest);
        obs.setDischargeDestination(destination);
        return fillNames(obsRepository.save(obs));
    }

    @Transactional(readOnly = true)
    public List<EmergencyObservation> listOngoingObservations() {
        return obsRepository.findByStatusOrderByAdmitTimeDesc(ObservationStatus.OBSERVING).stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EmergencyObservation> listByVisitObservations(Long visitId) {
        return obsRepository.findByVisitIdOrderByAdmitTimeDesc(visitId).stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    private EmergencyRescue fillNames(EmergencyRescue r) {
        if (r.getPatientId() != null) {
            patientRepository.findById(r.getPatientId()).ifPresent(p -> r.setPatientName(p.getName()));
        }
        return r;
    }

    private EmergencyObservation fillNames(EmergencyObservation o) {
        if (o.getPatientId() != null) {
            patientRepository.findById(o.getPatientId()).ifPresent(p -> o.setPatientName(p.getName()));
        }
        return o;
    }

    private String generateNo(String prefix) {
        return prefix + LocalDateTime.now().format(NO_FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
