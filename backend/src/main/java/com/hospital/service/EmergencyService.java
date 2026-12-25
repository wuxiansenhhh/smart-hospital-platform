package com.hospital.service;

import com.hospital.common.BusinessConflictException;
import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.User;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.dto.AdmitRequest;
import com.hospital.dto.EmergencyVisitCompleteRequest;
import com.hospital.dto.EmergencyVisitRequest;
import com.hospital.dto.TriageRequest;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 急诊管理服务：预检分诊（自动分级算法）→ 急诊就诊（接诊/病历/转归）。
 *
 * <p>分诊级别算法基于国家急诊预检分诊标准（5 级）：
 * <ul>
 *   <li>I 级 濒危：生命体征严重异常 + 危重主诉 → 立即抢救（绿色通道）</li>
 *   <li>II 级 危重：生命体征异常或危重主诉 → 10 分钟内</li>
 *   <li>III 级 急症：中度异常或急症主诉 → 30 分钟内</li>
 *   <li>IV 级 亚急症：轻度异常 → 1 小时内</li>
 *   <li>V 级 非紧急：稳定 → 2 小时内</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmergencyService {

    private final EmergencyTriageRepository triageRepository;
    private final EmergencyVisitRepository visitRepository;
    private final EmergencyObservationRepository observationRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final InpatientService inpatientService;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 危重主诉关键词（I/II 级触发） */
    private static final String[] CRITICAL_KEYWORDS = {
            "胸痛", "胸闷", "呼吸困难", "窒息", "抽搐", "昏迷", "意识障碍", "休克",
            "大出血", "心脏骤停", "紫绀", "发绀", "无脉搏", "濒死"
    };
    /** 急症主诉关键词（III 级触发） */
    private static final String[] URGENT_KEYWORDS = {
            "剧烈腹痛", "外伤", "高热", "呕血", "便血", "眩晕", "脱水"
    };
    /** 卒中主诉关键词（卒中中心绿色通道） */
    private static final String[] STROKE_KEYWORDS = {
            "偏瘫", "肢体无力", "言语不清", "口角歪斜", "吞咽困难", "视物模糊"
    };

    /**
     * 急诊分诊：录入主诉与生命体征，自动计算分诊级别与绿色通道。
     */
    @Transactional
    public EmergencyTriage triage(TriageRequest req, Long nurseId) {
        Patient patient = patientRepository.findById(req.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        User nurse = userRepository.findById(nurseId)
                .orElseThrow(() -> new BusinessException(404, "护士账号不存在"));

        // 计算分诊评分与级别
        TriageResult result = calculateLevel(req);
        log.info("急诊分诊：患者{} 主诉={} 评分={} 级别={} 绿色通道={}",
                patient.getName(), req.getChiefComplaint(), result.score, result.level, result.channel);

        EmergencyTriage t = new EmergencyTriage();
        t.setTriageNo(generateNo("TRG"));
        t.setPatientId(patient.getId());
        t.setNurseId(nurseId);
        t.setChiefComplaint(req.getChiefComplaint());
        t.setTemperature(req.getTemperature());
        t.setPulse(req.getPulse());
        t.setRespiration(req.getRespiration());
        t.setSystolic(req.getSystolic());
        t.setDiastolic(req.getDiastolic());
        t.setSpo2(req.getSpo2());
        t.setConsciousness(req.getConsciousness());
        t.setTriageLevel(result.level);
        t.setGreenChannel(result.channel);
        t.setScore(result.score);
        t.setRationale(String.join("；", result.reasons));
        EmergencyTriage saved = triageRepository.save(t);

        // 自动创建急诊就诊记录
        EmergencyVisit visit = new EmergencyVisit();
        visit.setVisitNo(generateNo("ERV"));
        visit.setTriageId(saved.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel(result.level.name());
        visit.setStatus(result.level == TriageLevel.I ? EmergencyVisitStatus.RESCUING : EmergencyVisitStatus.WAITING);
        visit.setChiefComplaint(req.getChiefComplaint());
        EmergencyVisit savedVisit = visitRepository.save(visit);

        saved.setPatientName(patient.getName());
        saved.setNurseName(nurse.getName());
        saved.setVisitId(savedVisit.getId());
        return saved;
    }

    /**
     * 分诊级别自动计算：生命体征 + 主诉关键词综合评分。
     */
    private TriageResult calculateLevel(TriageRequest req) {
        TriageResult r = new TriageResult();
        String complaint = req.getChiefComplaint() == null ? "" : req.getChiefComplaint();

        // 1. 生命体征评分
        if (req.getSystolic() != null) {
            int sbp = req.getSystolic();
            if (sbp < 70 || sbp > 220) addVitalScore(r, sbp < 70 ? 3 : 2, "收缩压" + sbp + "mmHg");
            else if (sbp < 90 || sbp > 200) addVitalScore(r, 2, "收缩压" + sbp + "mmHg");
            else if (sbp < 100) addVitalScore(r, 1, "收缩压偏低" + sbp + "mmHg");
        }
        if (req.getDiastolic() != null && req.getDiastolic() < 50) {
            addVitalScore(r, 2, "舒张压偏低" + req.getDiastolic() + "mmHg");
        }
        if (req.getPulse() != null) {
            int p = req.getPulse();
            if (p < 40 || p > 140) addVitalScore(r, 3, "脉搏" + p + "次/分");
            else if (p > 120) addVitalScore(r, 2, "脉搏" + p + "次/分");
            else if (p > 110 || p < 50) addVitalScore(r, 1, "脉搏" + p + "次/分");
        }
        if (req.getRespiration() != null) {
            int rr = req.getRespiration();
            if (rr < 8 || rr > 35) addVitalScore(r, 3, "呼吸" + rr + "次/分");
            else if (rr > 30) addVitalScore(r, 2, "呼吸" + rr + "次/分");
            else if (rr > 24 || rr < 12) addVitalScore(r, 1, "呼吸" + rr + "次/分");
        }
        if (req.getTemperature() != null) {
            double t = req.getTemperature();
            if (t < 35 || t >= 40) addVitalScore(r, 2, "体温" + t + "℃");
            else if (t >= 39) addVitalScore(r, 1, "高热" + t + "℃");
        }
        if (req.getSpo2() != null) {
            int spo2 = req.getSpo2();
            if (spo2 < 90) addVitalScore(r, 3, "血氧" + spo2 + "%");
            else if (spo2 < 93) addVitalScore(r, 2, "血氧" + spo2 + "%");
            else if (spo2 < 95) addVitalScore(r, 1, "血氧" + spo2 + "%");
        }
        if (req.getConsciousness() != null && !"清醒".equals(req.getConsciousness())) {
            String c = req.getConsciousness();
            if (c.contains("昏迷")) addVitalScore(r, 3, "意识障碍：" + c);
            else addVitalScore(r, 2, "意识改变：" + c);
        }

        // 2. 主诉关键词
        boolean critical = containsAny(complaint, CRITICAL_KEYWORDS);
        boolean urgent = containsAny(complaint, URGENT_KEYWORDS);
        boolean stroke = containsAny(complaint, STROKE_KEYWORDS);
        if (critical) addVitalScore(r, 3, "危重主诉：" + complaint);
        else if (urgent) addVitalScore(r, 2, "急症主诉：" + complaint);

        // 3. 综合定级
        if (r.score >= 6 || critical) {
            r.level = TriageLevel.I;
        } else if (r.score >= 4) {
            r.level = TriageLevel.II;
        } else if (r.score >= 2) {
            r.level = TriageLevel.III;
        } else if (r.score >= 1) {
            r.level = TriageLevel.IV;
        } else {
            r.level = TriageLevel.V;
        }

        // 4. 绿色通道判定
        if (containsAny(complaint, new String[]{"胸痛", "胸闷"}) && r.level.ordinal() <= 1) {
            r.channel = GreenChannel.CHEST_PAIN;
        } else if (stroke) {
            r.channel = GreenChannel.STROKE;
        } else if (containsAny(complaint, new String[]{"外伤", "车祸", "坠落", "砸伤", "挤压"}) && r.level.ordinal() <= 2) {
            r.channel = GreenChannel.TRAUMA;
        }
        if (r.channel != GreenChannel.NONE) {
            r.reasons.add("触发绿色通道：" + r.channel);
        }
        return r;
    }

    private void addVitalScore(TriageResult r, int delta, String reason) {
        r.score += delta;
        r.reasons.add(reason + "(+" + delta + ")");
    }

    private boolean containsAny(String text, String[] keywords) {
        for (String k : keywords) {
            if (text.contains(k)) return true;
        }
        return false;
    }

    // ---------- 急诊就诊 ----------

    /** 医生接诊。 */
    @Transactional(rollbackFor = Exception.class)
    public EmergencyVisit receive(Long visitId, Long doctorId) {
        EmergencyVisit visit = visitRepository.lockVisit(visitId)
                .orElseThrow(() -> new BusinessException(404, "急诊就诊记录不存在"));
        if (visit.getStatus() == EmergencyVisitStatus.COMPLETED) {
            throw new BusinessConflictException("就诊已结束，不可再次接诊");
        }
        if (visit.getStatus() == EmergencyVisitStatus.OBSERVING) {
            throw new BusinessConflictException("就诊处于留观中，不可覆盖为诊疗状态");
        }
        visit.setDoctorId(doctorId);
        visit.setStatus(EmergencyVisitStatus.IN_TREATMENT);
        visit.setDoctorTime(LocalDateTime.now());
        return fillNames(visitRepository.save(visit));
    }

    /** 保存急诊病历。 */
    @Transactional
    public EmergencyVisit saveEmr(EmergencyVisitRequest req) {
        EmergencyVisit visit = visitRepository.findById(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));
        if (req.getChiefComplaint() != null) visit.setChiefComplaint(req.getChiefComplaint());
        if (req.getPresentIllness() != null) visit.setPresentIllness(req.getPresentIllness());
        if (req.getPastHistory() != null) visit.setPastHistory(req.getPastHistory());
        if (req.getPhysicalExam() != null) visit.setPhysicalExam(req.getPhysicalExam());
        if (req.getDiagnosis() != null) visit.setDiagnosis(req.getDiagnosis());
        if (req.getTreatmentPlan() != null) visit.setTreatmentPlan(req.getTreatmentPlan());
        return fillNames(visitRepository.save(visit));
    }

    /** 结束就诊（填写转归）。存在有效留观时必须先离观或转住院，普通 complete 不得自动离观。 */
    @Transactional(rollbackFor = Exception.class)
    public EmergencyVisit complete(EmergencyVisitCompleteRequest req) {
        EmergencyVisit visit = visitRepository.lockVisit(req.getVisitId())
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在"));
        if (visit.getStatus() == EmergencyVisitStatus.COMPLETED) {
            throw new BusinessConflictException("就诊已结束");
        }
        if (observationRepository.findActiveByVisitId(visit.getId()).isPresent()) {
            throw new BusinessConflictException("就诊存在有效留观记录，请先办理离观或转住院");
        }
        if (req.getDiagnosis() != null) visit.setDiagnosis(req.getDiagnosis());
        if (req.getTreatmentPlan() != null) visit.setTreatmentPlan(req.getTreatmentPlan());
        visit.setOutcome(req.getOutcome());
        visit.setStatus(EmergencyVisitStatus.COMPLETED);
        visit.setEndTime(LocalDateTime.now());
        return fillNames(visitRepository.save(visit));
    }

    @Transactional(readOnly = true)
    public EmergencyVisit getVisit(Long id) {
        return fillNames(visitRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "就诊记录不存在")));
    }

    /** 今日急诊就诊列表。 */
    @Transactional(readOnly = true)
    public List<EmergencyVisit> listToday() {
        LocalDateTime start = LocalDateTime.now().toLocalDate().atStartOfDay();
        return visitRepository.findAllByOrderByVisitTimeDesc().stream()
                .filter(v -> v.getVisitTime() != null && !v.getVisitTime().isBefore(start))
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 待接诊/抢救中列表。 */
    @Transactional(readOnly = true)
    public List<EmergencyVisit> listActive() {
        List<EmergencyVisit> list = new ArrayList<>();
        list.addAll(visitRepository.findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus.WAITING));
        list.addAll(visitRepository.findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus.IN_TREATMENT));
        list.addAll(visitRepository.findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus.RESCUING));
        list.addAll(visitRepository.findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus.OBSERVING));
        return list.stream().map(this::fillNames).collect(Collectors.toList());
    }

    // ---------- 分诊记录查询 ----------

    @Transactional(readOnly = true)
    public List<EmergencyTriage> listTriage() {
        return triageRepository.findAllByOrderByTriageTimeDesc().stream()
                .map(this::fillTriageNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EmergencyTriage getTriage(Long id) {
        return fillTriageNames(triageRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "分诊记录不存在")));
    }

    // ---------- 急诊转住院 ----------

    /** 急诊一键转住院：生成住院证 + 关联急诊诊断 + 更新急诊就诊转归。 */
    @Transactional(rollbackFor = Exception.class)
    public com.hospital.domain.InpatientAdmission transferToInpatient(Long visitId,
                                                                       Long deptId,
                                                                       Long doctorId,
                                                                       Long bedId,
                                                                       Long operatorId) {
        EmergencyVisit visit = visitRepository.lockVisit(visitId)
                .orElseThrow(() -> new BusinessException(404, "急诊就诊记录不存在"));
        if (visit.getStatus() == EmergencyVisitStatus.COMPLETED) {
            throw new BusinessConflictException("就诊已结束，不可转住院");
        }
        // 6.2D 第二批：完整转住院闭环在第五批实现。
        // 在此之前，存在有效留观的就诊不允许经旧入口创建住院记录而留下未关闭的留观。
        if (observationRepository.findActiveByVisitId(visit.getId()).isPresent()) {
            throw new BusinessConflictException("就诊存在有效留观记录，完整转住院流程尚未开放");
        }

        AdmitRequest req = new AdmitRequest();
        req.setPatientId(visit.getPatientId());
        req.setDeptId(deptId);
        req.setDoctorId(doctorId);
        req.setBedId(bedId);
        req.setAdmissionDiagnosis(visit.getDiagnosis() != null ? visit.getDiagnosis() : "急诊入院");

        com.hospital.domain.InpatientAdmission admission = inpatientService.admit(req, operatorId);

        // 急诊就诊状态切换为已转科
        visit.setStatus(EmergencyVisitStatus.COMPLETED);
        visit.setOutcome(VisitOutcome.ADMISSION);
        visit.setEndTime(LocalDateTime.now());
        visitRepository.save(visit);

        log.info("急诊转住院：visitId={} → admissionId={} dept={} doctor={} bed={}",
                visitId, admission.getId(), deptId, doctorId, bedId);
        return admission;
    }

    private EmergencyTriage fillTriageNames(EmergencyTriage t) {
        if (t.getPatientId() != null) {
            patientRepository.findById(t.getPatientId()).ifPresent(p -> t.setPatientName(p.getName()));
        }
        if (t.getNurseId() != null) {
            userRepository.findById(t.getNurseId()).ifPresent(u -> t.setNurseName(u.getName()));
        }
        return t;
    }

    private EmergencyVisit fillNames(EmergencyVisit v) {
        if (v.getPatientId() != null) {
            patientRepository.findById(v.getPatientId()).ifPresent(p -> {
                v.setPatientName(p.getName());
                v.setGender(p.getGender());
            });
        }
        if (v.getDoctorId() != null) {
            userRepository.findById(v.getDoctorId()).ifPresent(u -> v.setDoctorName(u.getName()));
        }
        return v;
    }

    private String generateNo(String prefix) {
        return prefix + LocalDateTime.now().format(NO_FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    /** 分诊计算中间结果。 */
    private static class TriageResult {
        int score = 0;
        TriageLevel level = TriageLevel.IV;
        GreenChannel channel = GreenChannel.NONE;
        final List<String> reasons = new ArrayList<>();
    }
}
