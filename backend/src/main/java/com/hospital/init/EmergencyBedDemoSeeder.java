package com.hospital.init;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.domain.Bed;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyBedStatusLog;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.Patient;
import com.hospital.domain.User;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.repository.BedRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 6.2C 急诊留观床位演示数据 Seeder。
 *
 * <p>只允许在 {@code demo} profile 且 {@code app.demo-data.enabled=true} 时加载；
 * demo 与 dev/prod 的组合由 {@link DatabaseConstraintPreflight} 在 Context refresh 之前拒绝。</p>
 *
 * <p>四态：ABSENT 完整初始化（单事务）｜COMPLETE 直接跳过｜PARTIAL / CONFLICT 抛异常且零写入。
 * 判定顺序 CONFLICT &gt; PARTIAL &gt; COMPLETE &gt; ABSENT，判定阶段只读。</p>
 *
 * <p>OCCUPIED 不落库：5 张在观床的 {@code operationalStatus} 必须为 AVAILABLE，
 * 占用由有效留观记录（active_bed_id / active_visit_id）推导。</p>
 */
@Slf4j
@Component
@Profile("demo")
@ConditionalOnProperty(prefix = "app.demo-data", name = "enabled", havingValue = "true")
public class EmergencyBedDemoSeeder {

    static final String BED_JSON = "demo/emergency-beds.json";
    public static final String ADMISSION_NO = "ADM-DEMO-007";
    static final String INTERNAL_DEPT_NAME = "内科";
    static final String ER_DEPT_NAME = "急诊科";
    static final String INTERNAL_WARD_NAME = "内科一病区";
    static final int BED_COUNT = 16;
    static final int CASE_COUNT = 8;

    private static final String[] PATIENT_NAMES = {
            "演示患者-001", "演示患者-002", "演示患者-003", "演示患者-004",
            "演示患者-005", "演示患者-006", "演示患者-007", "演示患者-008"};
    private static final String[] ID_CARDS = {
            "DEMO00000000000001", "DEMO00000000000002", "DEMO00000000000003", "DEMO00000000000004",
            "DEMO00000000000005", "DEMO00000000000006", "DEMO00000000000007", "DEMO00000000000008"};
    private static final String[] TRIAGE_NOS = {
            "TRG-DEMO-001", "TRG-DEMO-002", "TRG-DEMO-003", "TRG-DEMO-004",
            "TRG-DEMO-005", "TRG-DEMO-006", "TRG-DEMO-007", "TRG-DEMO-008"};
    private static final String[] VISIT_NOS = {
            "ERV-DEMO-001", "ERV-DEMO-002", "ERV-DEMO-003", "ERV-DEMO-004",
            "ERV-DEMO-005", "ERV-DEMO-006", "ERV-DEMO-007", "ERV-DEMO-008"};
    private static final String[] OBS_NOS = {
            "OBS-DEMO-001", "OBS-DEMO-002", "OBS-DEMO-003", "OBS-DEMO-004",
            "OBS-DEMO-005", "OBS-DEMO-006", "OBS-DEMO-007", "OBS-DEMO-008"};
    /** 8 组演示病例占用的床位，顺序与 OBS_NOS 对齐 */
    private static final String[] CASE_BED_NOS = {
            "OBS-29-01", "OBS-29-02", "OBS-29-03", "OBS-29-04",
            "OBS-30-01", "OBS-31-01", "OBS-31-02", "OBS-31-04"};
    private static final ObservationStatus[] CASE_STATUS = {
            ObservationStatus.OBSERVING, ObservationStatus.OBSERVING, ObservationStatus.DISCHARGED,
            ObservationStatus.DISCHARGED, ObservationStatus.OBSERVING, ObservationStatus.OBSERVING,
            ObservationStatus.ADMITTED, ObservationStatus.OBSERVING};
    /** 入观时间相对锚点的小时数（锚点前 N 小时） */
    private static final int[] ADMIT_HOURS_AGO = {26, 9, 20, 30, 4, 52, 56, 2};
    /** 离观时间相对锚点的小时数；0 表示未离观 */
    private static final int[] DISCHARGE_HOURS_AGO = {0, 0, 15, 1, 0, 0, 50, 0};
    private static final String[] CHIEF_COMPLAINTS = {
            "突发胸痛伴胸闷 2 小时", "持续性上腹痛伴恶心 6 小时", "行走时不慎跌倒致左踝肿痛",
            "头晕伴视物旋转半天", "发热伴咽痛 1 天", "活动后气促加重 2 天",
            "慢性咳嗽咳痰加重伴喘息 3 天", "心悸伴乏力 5 小时"};
    private static final TriageLevel[] TRIAGE_LEVELS = {
            TriageLevel.II, TriageLevel.III, TriageLevel.II, TriageLevel.III,
            TriageLevel.IV, TriageLevel.II, TriageLevel.III, TriageLevel.IV};
    private static final String[] OBS_DIAGNOSES = {
            "急性冠脉综合征待排", "急性胃炎", "左踝关节扭伤", "眩晕综合征",
            "急性上呼吸道感染", "慢性阻塞性肺疾病急性加重", "慢性阻塞性肺疾病急性加重", "心律失常待查"};
    private static final String OUT_OF_SERVICE_BED_NO = "OBS-30-02";
    private static final String OUT_OF_SERVICE_REASON = "床栏损坏待维修";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final EmergencyBedRepository bedRepository;
    private final EmergencyBedStatusLogRepository logRepository;
    private final PatientRepository patientRepository;
    private final EmergencyTriageRepository triageRepository;
    private final EmergencyVisitRepository visitRepository;
    private final EmergencyObservationRepository observationRepository;
    private final InpatientAdmissionRepository admissionRepository;
    private final BedRepository inpatientBedRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Autowired
    public EmergencyBedDemoSeeder(Environment environment,
                                  EmergencyBedRepository bedRepository,
                                  EmergencyBedStatusLogRepository logRepository,
                                  PatientRepository patientRepository,
                                  EmergencyTriageRepository triageRepository,
                                  EmergencyVisitRepository visitRepository,
                                  EmergencyObservationRepository observationRepository,
                                  InpatientAdmissionRepository admissionRepository,
                                  BedRepository inpatientBedRepository,
                                  DepartmentRepository departmentRepository,
                                  DoctorRepository doctorRepository,
                                  UserRepository userRepository) {
        this(bedRepository, logRepository, patientRepository, triageRepository, visitRepository,
                observationRepository, admissionRepository, inpatientBedRepository,
                departmentRepository, doctorRepository, userRepository,
                Clock.system(ZoneId.of(environment.getProperty("app.demo-data.zone", "Asia/Shanghai"))));
    }

    /** 包级私有构造器：仅供测试注入固定 Clock。 */
    EmergencyBedDemoSeeder(EmergencyBedRepository bedRepository,
                           EmergencyBedStatusLogRepository logRepository,
                           PatientRepository patientRepository,
                           EmergencyTriageRepository triageRepository,
                           EmergencyVisitRepository visitRepository,
                           EmergencyObservationRepository observationRepository,
                           InpatientAdmissionRepository admissionRepository,
                           BedRepository inpatientBedRepository,
                           DepartmentRepository departmentRepository,
                           DoctorRepository doctorRepository,
                           UserRepository userRepository,
                           Clock clock) {
        this.bedRepository = bedRepository;
        this.logRepository = logRepository;
        this.patientRepository = patientRepository;
        this.triageRepository = triageRepository;
        this.visitRepository = visitRepository;
        this.observationRepository = observationRepository;
        this.admissionRepository = admissionRepository;
        this.inpatientBedRepository = inpatientBedRepository;
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(rollbackFor = Exception.class)
    public void run() {
        List<BedSpec> specs = loadBedSpecs();
        Inspection inspection = inspect(specs);
        switch (inspection.state) {
            case COMPLETE:
                log.info("6.2C 演示数据已完整存在，跳过初始化（零写入）");
                return;
            case PARTIAL:
                throw new IllegalStateException("[6.2C] 演示数据处于 PARTIAL 状态，拒绝启动且不补写："
                        + inspection.problems);
            case CONFLICT:
                throw new IllegalStateException("[6.2C] 演示数据存在 CONFLICT，拒绝启动且不覆盖："
                        + inspection.problems);
            case ABSENT:
            default:
                seedAll(specs);
                break;
        }
    }

    /** 时间锚点：业务时区当天 08:00；若晚于当前时间则回退一天，保证偏移不落入未来。 */
    public static LocalDateTime anchorFor(Clock clock) {
        LocalDateTime anchor = LocalDate.now(clock).atTime(8, 0);
        if (anchor.isAfter(LocalDateTime.now(clock))) {
            anchor = anchor.minusDays(1);
        }
        return anchor;
    }

    // ------------------------------------------------------------ JSON 真源

    List<BedSpec> loadBedSpecs() {
        try (InputStream in = new ClassPathResource(BED_JSON).getInputStream()) {
            JsonNode root = MAPPER.readTree(in);
            JsonNode beds = root.get("beds");
            if (beds == null || !beds.isArray() || beds.size() != BED_COUNT) {
                throw new IllegalStateException("[6.2C] " + BED_JSON + " 必须包含 " + BED_COUNT + " 条床位");
            }
            List<BedSpec> specs = new ArrayList<BedSpec>();
            for (JsonNode node : beds) {
                BedSpec spec = new BedSpec();
                spec.bedNo = node.path("bedNo").asText();
                spec.sceneBedId = node.path("sceneBedId").asText();
                spec.sceneRoomId = node.path("sceneRoomId").asText();
                if (spec.bedNo.isEmpty() || spec.sceneBedId.isEmpty() || spec.sceneRoomId.isEmpty()) {
                    throw new IllegalStateException("[6.2C] " + BED_JSON + " 存在不完整床位记录：" + node);
                }
                specs.add(spec);
            }
            return specs;
        } catch (IOException e) {
            throw new IllegalStateException("[6.2C] 无法读取床位真源副本 " + BED_JSON, e);
        }
    }

    // ------------------------------------------------------------ 四态判定

    Inspection inspect(List<BedSpec> specs) {
        Inspection result = new Inspection();
        boolean anyPresent = false;

        Map<String, EmergencyBed> beds = new LinkedHashMap<String, EmergencyBed>();
        Map<Integer, Patient> patients = new LinkedHashMap<Integer, Patient>();
        Map<Integer, EmergencyTriage> triages = new LinkedHashMap<Integer, EmergencyTriage>();
        Map<Integer, EmergencyVisit> visits = new LinkedHashMap<Integer, EmergencyVisit>();
        Map<Integer, EmergencyObservation> observations = new LinkedHashMap<Integer, EmergencyObservation>();

        for (BedSpec spec : specs) {
            EmergencyBed byNo = bedRepository.findByBedNo(spec.bedNo).orElse(null);
            EmergencyBed byScene = bedRepository.findBySceneBedId(spec.sceneBedId).orElse(null);
            if (byNo != null) {
                anyPresent = true;
                beds.put(spec.bedNo, byNo);
                if (!Boolean.TRUE.equals(byNo.getDemoData())) {
                    result.conflicts.add("bedNo=" + spec.bedNo + " 已存在但不是演示资源");
                }
                if (!spec.sceneBedId.equals(byNo.getSceneBedId())
                        || !spec.sceneRoomId.equals(byNo.getSceneRoomId())) {
                    result.conflicts.add("bedNo=" + spec.bedNo + " 的 scene 三元组与真源不一致");
                }
                if (byNo.getOperationalStatus() != expectedStatus(spec.bedNo)) {
                    result.problems.add("bedNo=" + spec.bedNo + " 运营态="
                            + byNo.getOperationalStatus() + "，预期=" + expectedStatus(spec.bedNo));
                }
                if (!reasonMatches(spec.bedNo, byNo.getStatusReason())) {
                    result.problems.add("bedNo=" + spec.bedNo + " statusReason 与预期不一致");
                }
            }
            if (byScene != null) {
                anyPresent = true;
                if (byNo == null || !spec.bedNo.equals(byScene.getBedNo())) {
                    result.conflicts.add("sceneBedId=" + spec.sceneBedId + " 已被 bedNo="
                            + byScene.getBedNo() + " 占用");
                }
            }
        }

        for (int i = 0; i < CASE_COUNT; i++) {
            Patient patient = patientRepository.findByIdCard(ID_CARDS[i]).orElse(null);
            if (patient != null) {
                anyPresent = true;
                patients.put(i, patient);
                if (!PATIENT_NAMES[i].equals(patient.getName())) {
                    result.conflicts.add("idCard=" + ID_CARDS[i] + " 已存在但姓名不是 " + PATIENT_NAMES[i]);
                }
            }

            EmergencyTriage triage = triageRepository.findByTriageNo(TRIAGE_NOS[i]).orElse(null);
            if (triage != null) {
                anyPresent = true;
                triages.put(i, triage);
                if (patient != null && !patient.getId().equals(triage.getPatientId())) {
                    result.conflicts.add("triageNo=" + TRIAGE_NOS[i] + " 的 patientId 与演示患者不一致");
                }
            }

            EmergencyVisit visit = visitRepository.findByVisitNo(VISIT_NOS[i]).orElse(null);
            if (visit != null) {
                anyPresent = true;
                visits.put(i, visit);
                if (patient != null && !patient.getId().equals(visit.getPatientId())) {
                    result.conflicts.add("visitNo=" + VISIT_NOS[i] + " 的 patientId 与演示患者不一致");
                }
                if (triage != null && !triage.getId().equals(visit.getTriageId())) {
                    result.problems.add("visitNo=" + VISIT_NOS[i] + " 未关联 " + TRIAGE_NOS[i]);
                }
            }

            EmergencyObservation observation = observationRepository.findByObsNo(OBS_NOS[i]).orElse(null);
            if (observation != null) {
                anyPresent = true;
                observations.put(i, observation);
                if (!Boolean.TRUE.equals(observation.getDemoData())) {
                    result.conflicts.add("obsNo=" + OBS_NOS[i] + " 已存在但不是演示记录");
                }
                if (patient != null && !patient.getId().equals(observation.getPatientId())) {
                    result.conflicts.add("obsNo=" + OBS_NOS[i] + " 的 patientId 与演示患者不一致");
                }
                if (visit != null && !visit.getId().equals(observation.getVisitId())) {
                    result.problems.add("obsNo=" + OBS_NOS[i] + " 未关联 " + VISIT_NOS[i]);
                }
                EmergencyBed bed = beds.get(CASE_BED_NOS[i]);
                if (bed != null && !bed.getId().equals(observation.getBedId())) {
                    result.problems.add("obsNo=" + OBS_NOS[i] + " 未使用预期床位 " + CASE_BED_NOS[i]);
                }
                if (observation.getStatus() != CASE_STATUS[i]) {
                    result.problems.add("obsNo=" + OBS_NOS[i] + " status="
                            + observation.getStatus() + "，预期=" + CASE_STATUS[i]);
                }
                checkObservationShape(i, observation, result);
            }
        }

        InpatientAdmission admission = null;
        for (InpatientAdmission candidate : admissionRepository.findAll()) {
            if (ADMISSION_NO.equals(candidate.getAdmissionNo())) {
                admission = candidate;
                break;
            }
        }
        if (admission != null) {
            anyPresent = true;
            Patient patient007 = patients.get(6);
            if (patient007 != null && !patient007.getId().equals(admission.getPatientId())) {
                result.conflicts.add(ADMISSION_NO + " 已存在但 patientId 不是演示患者-007");
            }
        }

        // 唯一占位键：目标床 / 目标就诊不得被其他业务记录占用
        for (int i = 0; i < CASE_COUNT; i++) {
            EmergencyBed bed = beds.get(CASE_BED_NOS[i]);
            if (bed != null) {
                EmergencyObservation active = observationRepository.findActiveByBedId(bed.getId()).orElse(null);
                if (active != null && !OBS_NOS[i].equals(active.getObsNo())) {
                    result.conflicts.add("床位 " + CASE_BED_NOS[i] + " 已被非演示在观记录占用："
                            + active.getObsNo());
                }
            }
            EmergencyVisit visit = visits.get(i);
            if (visit != null) {
                EmergencyObservation active = observationRepository.findActiveByVisitId(visit.getId()).orElse(null);
                if (active != null && !OBS_NOS[i].equals(active.getObsNo())) {
                    result.conflicts.add("就诊 " + VISIT_NOS[i] + " 已被非演示在观记录占用："
                            + active.getObsNo());
                }
            }
        }

        if (!result.conflicts.isEmpty()) {
            result.state = State.CONFLICT;
            result.problems.addAll(0, result.conflicts);
            return result;
        }
        if (!anyPresent) {
            result.state = State.ABSENT;
            return result;
        }

        verifyComplete(specs, beds, patients, triages, visits, observations, admission, result);
        result.state = result.problems.isEmpty() ? State.COMPLETE : State.PARTIAL;
        return result;
    }

    private void checkObservationShape(int index, EmergencyObservation observation, Inspection result) {
        if (CASE_STATUS[index] == ObservationStatus.OBSERVING) {
            if (observation.getDischargeTime() != null) {
                result.problems.add("obsNo=" + OBS_NOS[index] + " 在观但存在离观时间");
            }
            if (observation.getActiveBedId() == null || observation.getActiveVisitId() == null) {
                result.problems.add("obsNo=" + OBS_NOS[index] + " 在观但 active 占位为空");
            }
        } else {
            if (observation.getDischargeTime() == null) {
                result.problems.add("obsNo=" + OBS_NOS[index] + " 已结束但离观时间为空");
            }
            if (observation.getActiveBedId() != null || observation.getActiveVisitId() != null) {
                result.problems.add("obsNo=" + OBS_NOS[index] + " 已结束但仍保留 active 占位");
            }
        }
    }

    private void verifyComplete(List<BedSpec> specs,
                                Map<String, EmergencyBed> beds,
                                Map<Integer, Patient> patients,
                                Map<Integer, EmergencyTriage> triages,
                                Map<Integer, EmergencyVisit> visits,
                                Map<Integer, EmergencyObservation> observations,
                                InpatientAdmission admission,
                                Inspection result) {
        if (beds.size() != BED_COUNT) {
            result.problems.add("演示床位存在 " + beds.size() + " 张，预期 " + BED_COUNT);
        }
        for (BedSpec spec : specs) {
            if (!beds.containsKey(spec.bedNo)) {
                result.problems.add("缺少床位 " + spec.bedNo);
            }
        }
        for (int i = 0; i < CASE_COUNT; i++) {
            if (!patients.containsKey(i)) {
                result.problems.add("缺少患者 " + PATIENT_NAMES[i]);
            }
            if (!triages.containsKey(i)) {
                result.problems.add("缺少分诊 " + TRIAGE_NOS[i]);
            }
            if (!visits.containsKey(i)) {
                result.problems.add("缺少就诊 " + VISIT_NOS[i]);
            }
            if (!observations.containsKey(i)) {
                result.problems.add("缺少留观 " + OBS_NOS[i]);
            }
        }
        if (admission == null) {
            result.problems.add("缺少住院记录 " + ADMISSION_NO);
        } else {
            Patient patient007 = patients.get(6);
            if (patient007 == null) {
                result.problems.add(ADMISSION_NO + " 缺少对应演示患者");
            } else if (admission.getBedId() == null) {
                result.problems.add(ADMISSION_NO + " 未关联住院床位");
            } else {
                Bed inpatientBed = inpatientBedRepository.findById(admission.getBedId()).orElse(null);
                if (inpatientBed == null) {
                    result.problems.add(ADMISSION_NO + " 关联的住院床位不存在");
                } else {
                    if (inpatientBed.getStatus() != BedStatus.OCCUPIED
                            || !patient007.getId().equals(inpatientBed.getOccupiedBy())) {
                        result.problems.add(ADMISSION_NO + " 的住院床位未被演示患者-007 占用");
                    }
                    if (!INTERNAL_WARD_NAME.equals(inpatientBed.getWardName())) {
                        result.problems.add(ADMISSION_NO + " 的住院床位不在 " + INTERNAL_WARD_NAME);
                    }
                }
            }
            Doctor admissionDoctor = admission.getDoctorId() == null ? null
                    : doctorRepository.findById(admission.getDoctorId()).orElse(null);
            if (admissionDoctor == null || !admission.getDeptId().equals(admissionDoctor.getDeptId())) {
                result.problems.add(ADMISSION_NO + " 的医生与住院科室归属不一致");
            }
            EmergencyVisit visit007 = visits.get(6);
            if (visit007 != null && !visit007.getDoctorId().equals(admission.getDoctorId())) {
                result.problems.add(ADMISSION_NO + " 的医生与 " + VISIT_NOS[6] + " 不一致");
            }
            if (admission.getStatus() != AdmissionStatus.ADMITTED) {
                result.problems.add(ADMISSION_NO + " status=" + admission.getStatus() + "，预期 ADMITTED");
            }
        }

        for (int i = 0; i < CASE_COUNT; i++) {
            EmergencyBed bed = beds.get(CASE_BED_NOS[i]);
            if (bed == null) {
                continue;
            }
            List<String> expected = expectedEvents(CASE_BED_NOS[i]);
            List<EmergencyBedStatusLog> actual = logRepository.findByBedIdOrderByChangedAtAsc(bed.getId());
            verifyLogs(i, expected, actual, observations.get(i), bed, result);
        }
        EmergencyBed outOfService = beds.get(OUT_OF_SERVICE_BED_NO);
        if (outOfService != null) {
            verifyLogs(-1, expectedEvents(OUT_OF_SERVICE_BED_NO),
                    logRepository.findByBedIdOrderByChangedAtAsc(outOfService.getId()), null, outOfService, result);
        }
        for (BedSpec spec : specs) {
            EmergencyBed bed = beds.get(spec.bedNo);
            if (bed == null || expectedEvents(spec.bedNo).size() > 0) {
                continue;
            }
            if (!logRepository.findByBedIdOrderByChangedAtAsc(bed.getId()).isEmpty()) {
                result.problems.add("床位 " + spec.bedNo + " 不应存在状态日志");
            }
        }
    }

    private void verifyLogs(int index, List<String> expected, List<EmergencyBedStatusLog> actual,
                            EmergencyObservation observation, EmergencyBed bed, Inspection result) {
        if (expected.size() != actual.size()) {
            result.problems.add("床位 " + bed.getBedNo() + " 状态日志=" + actual.size()
                    + " 条，预期 " + expected.size());
            return;
        }
        for (int i = 0; i < expected.size(); i++) {
            EmergencyBedStatusLog log = actual.get(i);
            if (!expected.get(i).equals(log.getEventType().name())) {
                result.problems.add("床位 " + bed.getBedNo() + " 第 " + (i + 1) + " 条日志事件="
                        + log.getEventType() + "，预期=" + expected.get(i));
                continue;
            }
            if ((log.getEventType() == EmergencyBedEventType.ASSIGNED
                    || log.getEventType() == EmergencyBedEventType.RELEASED)
                    && (observation == null || !observation.getId().equals(log.getObservationId()))) {
                result.problems.add("床位 " + bed.getBedNo() + " 的 " + log.getEventType()
                        + " 日志未关联对应留观记录");
            }
        }
    }

    private static List<String> expectedEvents(String bedNo) {
        List<String> events = new ArrayList<String>();
        if (outOfServiceBedNo(bedNo)) {
            events.add(EmergencyBedEventType.OUT_OF_SERVICE.name());
            return events;
        }
        for (int i = 0; i < CASE_COUNT; i++) {
            if (!CASE_BED_NOS[i].equals(bedNo)) {
                continue;
            }
            events.add(EmergencyBedEventType.ASSIGNED.name());
            if (CASE_STATUS[i] != ObservationStatus.OBSERVING) {
                events.add(EmergencyBedEventType.RELEASED.name());
            }
            if (i == 2 || i == 6) {
                events.add(EmergencyBedEventType.CLEANING_COMPLETED.name());
            }
            return events;
        }
        return events;
    }

    private static boolean outOfServiceBedNo(String bedNo) {
        return OUT_OF_SERVICE_BED_NO.equals(bedNo);
    }

    static EmergencyBedOperationalStatus expectedStatus(String bedNo) {
        if (outOfServiceBedNo(bedNo)) {
            return EmergencyBedOperationalStatus.OUT_OF_SERVICE;
        }
        if ("OBS-29-04".equals(bedNo)) {
            return EmergencyBedOperationalStatus.CLEANING;
        }
        return EmergencyBedOperationalStatus.AVAILABLE;
    }

    private static boolean reasonMatches(String bedNo, String reason) {
        if (outOfServiceBedNo(bedNo)) {
            return OUT_OF_SERVICE_REASON.equals(reason);
        }
        return reason == null;
    }

    // ------------------------------------------------------------ 初始化

    private void seedAll(List<BedSpec> specs) {
        LocalDateTime anchor = anchorFor(clock);

        Long nurseId = requireNurseId();
        Long internalDeptId = requireDepartmentId(INTERNAL_DEPT_NAME);
        Long erDeptId = requireDepartmentId(ER_DEPT_NAME);
        Long internalDoctorId = requireDoctorId(internalDeptId, INTERNAL_DEPT_NAME);
        Long erDoctorId = requireDoctorId(erDeptId, ER_DEPT_NAME);
        Bed inpatientBed = requireInternalEmptyBed(internalDeptId);

        Map<String, EmergencyBed> beds = createBeds(specs, anchor);
        List<Patient> patients = createPatients();

        Map<Integer, EmergencyObservation> observations = new LinkedHashMap<Integer, EmergencyObservation>();
        for (int i = 0; i < CASE_COUNT; i++) {
            Patient patient = patients.get(i);
            EmergencyBed bed = beds.get(CASE_BED_NOS[i]);
            Long doctorId = i == 6 ? internalDoctorId : erDoctorId;

            EmergencyTriage triage = createTriage(i, patient, nurseId, anchor);
            EmergencyVisit visit = createVisit(i, triage, patient, doctorId, anchor);
            EmergencyObservation observation = createObservation(i, visit, patient, bed, anchor);
            observations.put(i, observation);
        }

        createAdmission(patients.get(6), internalDeptId, internalDoctorId, inpatientBed, anchor);
        inpatientBed.setStatus(BedStatus.OCCUPIED);
        inpatientBed.setOccupiedBy(patients.get(6).getId());
        inpatientBedRepository.save(inpatientBed);

        createLogs(beds, observations, anchor);
        log.info("6.2C 演示数据初始化完成：{} 床、{} 患者、{} 留观、{} 床位日志、住院 {}",
                beds.size(), patients.size(), observations.size(), 14, ADMISSION_NO);
    }

    private Map<String, EmergencyBed> createBeds(List<BedSpec> specs, LocalDateTime anchor) {
        Map<String, EmergencyBed> beds = new LinkedHashMap<String, EmergencyBed>();
        for (BedSpec spec : specs) {
            EmergencyBed bed = new EmergencyBed();
            bed.setBedNo(spec.bedNo);
            bed.setBedType("OBSERVATION");
            bed.setAreaCode("ED-OBS");
            bed.setSceneRoomId(spec.sceneRoomId);
            bed.setSceneBedId(spec.sceneBedId);
            bed.setOperationalStatus(expectedStatus(spec.bedNo));
            if (outOfServiceBedNo(spec.bedNo)) {
                bed.setStatusReason(OUT_OF_SERVICE_REASON);
            }
            bed.setStatusChangedAt(lastEventTime(spec.bedNo, anchor));
            bed.setDemoData(Boolean.TRUE);
            beds.put(spec.bedNo, bedRepository.save(bed));
        }
        return beds;
    }

    private LocalDateTime lastEventTime(String bedNo, LocalDateTime anchor) {
        if (outOfServiceBedNo(bedNo)) {
            return anchor.minusHours(3);
        }
        if ("OBS-29-03".equals(bedNo)) {
            return anchor.minusHours(14);
        }
        if ("OBS-29-04".equals(bedNo)) {
            return anchor.minusHours(1);
        }
        if ("OBS-31-02".equals(bedNo)) {
            return anchor.minusHours(49);
        }
        for (int i = 0; i < CASE_COUNT; i++) {
            if (CASE_BED_NOS[i].equals(bedNo)) {
                return anchor.minusHours(ADMIT_HOURS_AGO[i]);
            }
        }
        return null;
    }

    private List<Patient> createPatients() {
        List<Patient> patients = new ArrayList<Patient>();
        for (int i = 0; i < CASE_COUNT; i++) {
            Patient patient = new Patient();
            patient.setName(PATIENT_NAMES[i]);
            patient.setGender(i % 2 == 0 ? 1 : 2);
            patient.setIdCard(ID_CARDS[i]);
            patient.setPhone("1380000" + String.format("%04d", i + 1));
            patient.setBirthDate(LocalDate.of(1950 + i * 5, (i % 12) + 1, (i % 28) + 1));
            patient.setAddress("演示地址（虚拟数据）");
            patient.setAllergyHistory(i == 0 ? "青霉素" : null);
            patients.add(patientRepository.save(patient));
        }
        return patients;
    }

    private EmergencyTriage createTriage(int index, Patient patient, Long nurseId, LocalDateTime anchor) {
        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo(TRIAGE_NOS[index]);
        triage.setPatientId(patient.getId());
        triage.setNurseId(nurseId);
        triage.setChiefComplaint(CHIEF_COMPLAINTS[index]);
        triage.setTemperature(36.5 + (index % 5) * 0.2);
        triage.setPulse(80 + index * 3);
        triage.setRespiration(18 + index % 4);
        triage.setSystolic(120 + index * 2);
        triage.setDiastolic(75 + index);
        triage.setSpo2(96 + index % 3);
        triage.setConsciousness("清醒");
        triage.setTriageLevel(TRIAGE_LEVELS[index]);
        triage.setGreenChannel(GreenChannel.NONE);
        triage.setScore(6 - index % 4);
        triage.setRationale("演示分诊数据：级别 " + TRIAGE_LEVELS[index] + "，评分为演示值");
        triage.setTriageTime(anchor.minusHours(ADMIT_HOURS_AGO[index]).minusHours(1));
        return triageRepository.save(triage);
    }

    private EmergencyVisit createVisit(int index, EmergencyTriage triage, Patient patient,
                                       Long doctorId, LocalDateTime anchor) {
        LocalDateTime triageTime = triage.getTriageTime();
        LocalDateTime dischargeTime = DISCHARGE_HOURS_AGO[index] == 0 ? null
                : anchor.minusHours(DISCHARGE_HOURS_AGO[index]);

        EmergencyVisit visit = new EmergencyVisit();
        visit.setVisitNo(VISIT_NOS[index]);
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setDoctorId(doctorId);
        visit.setTriageLevel(triage.getTriageLevel().name());
        visit.setStatus(CASE_STATUS[index] == ObservationStatus.OBSERVING
                ? EmergencyVisitStatus.OBSERVING : EmergencyVisitStatus.COMPLETED);
        visit.setChiefComplaint(CHIEF_COMPLAINTS[index]);
        visit.setPresentIllness(CHIEF_COMPLAINTS[index] + "，急诊留观演示病例");
        visit.setPastHistory("否认重大手术史（演示数据）");
        visit.setPhysicalExam("生命体征平稳，查体合作（演示数据）");
        visit.setDiagnosis(OBS_DIAGNOSES[index]);
        visit.setTreatmentPlan("留观监护、对症治疗（演示数据）");
        visit.setOutcome(CASE_STATUS[index] == ObservationStatus.DISCHARGED ? VisitOutcome.HOME
                : CASE_STATUS[index] == ObservationStatus.ADMITTED ? VisitOutcome.ADMISSION
                : VisitOutcome.OBSERVATION);
        visit.setVisitTime(triageTime);
        visit.setDoctorTime(triageTime.plusMinutes(10));
        visit.setEndTime(dischargeTime);
        return visitRepository.save(visit);
    }

    private EmergencyObservation createObservation(int index, EmergencyVisit visit, Patient patient,
                                                   EmergencyBed bed, LocalDateTime anchor) {
        EmergencyObservation observation = new EmergencyObservation();
        observation.setObsNo(OBS_NOS[index]);
        observation.setVisitId(visit.getId());
        observation.setPatientId(patient.getId());
        observation.setBedNo(bed.getBedNo());
        observation.setBedId(bed.getId());
        observation.setDemoData(Boolean.TRUE);
        observation.setObsDiagnosis(OBS_DIAGNOSES[index]);
        observation.setObsProgress("[演示] 留观期间生命体征平稳，按计划复查");
        observation.setAdmitTime(anchor.minusHours(ADMIT_HOURS_AGO[index]));
        observation.setStatus(CASE_STATUS[index]);
        if (CASE_STATUS[index] == ObservationStatus.OBSERVING) {
            observation.markActive();
        } else {
            observation.setDischargeTime(anchor.minusHours(DISCHARGE_HOURS_AGO[index]));
            observation.setDischargeDestination(CASE_STATUS[index] == ObservationStatus.ADMITTED
                    ? INTERNAL_WARD_NAME : "回家");
            observation.markClosed();
        }
        return observationRepository.save(observation);
    }

    private void createAdmission(Patient patient, Long deptId, Long doctorId, Bed bed,
                                 LocalDateTime anchor) {
        InpatientAdmission admission = new InpatientAdmission();
        admission.setAdmissionNo(ADMISSION_NO);
        admission.setPatientId(patient.getId());
        admission.setDeptId(deptId);
        admission.setDoctorId(doctorId);
        admission.setBedId(bed.getId());
        admission.setAdmissionTime(anchor.minusHours(50));
        admission.setAdmissionDiagnosis("慢性阻塞性肺病急性加重");
        admission.setDeposit(new BigDecimal("3000.00"));
        admission.setStatus(AdmissionStatus.ADMITTED);
        admissionRepository.save(admission);
    }

    private void createLogs(Map<String, EmergencyBed> beds,
                            Map<Integer, EmergencyObservation> observations,
                            LocalDateTime anchor) {
        int[] observing = {0, 1, 4, 5, 7};
        for (int index : observing) {
            logAssigned(beds.get(CASE_BED_NOS[index]), observations.get(index),
                    anchor.minusHours(ADMIT_HOURS_AGO[index]));
        }
        logAssigned(beds.get(CASE_BED_NOS[3]), observations.get(3), anchor.minusHours(30));
        logReleased(beds.get(CASE_BED_NOS[3]), observations.get(3), anchor.minusHours(1), "离观返回家中");

        logAssigned(beds.get(CASE_BED_NOS[2]), observations.get(2), anchor.minusHours(20));
        logReleased(beds.get(CASE_BED_NOS[2]), observations.get(2), anchor.minusHours(15), "离观返回家中");
        logCleaningCompleted(beds.get(CASE_BED_NOS[2]), anchor.minusHours(14));

        logAssigned(beds.get(CASE_BED_NOS[6]), observations.get(6), anchor.minusHours(56));
        logReleased(beds.get(CASE_BED_NOS[6]), observations.get(6), anchor.minusHours(50), "转入内科一病区");
        logCleaningCompleted(beds.get(CASE_BED_NOS[6]), anchor.minusHours(49));

        EmergencyBed outOfService = beds.get(OUT_OF_SERVICE_BED_NO);
        logRepository.save(log(outOfService, EmergencyBedEventType.OUT_OF_SERVICE,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.OUT_OF_SERVICE,
                null, OUT_OF_SERVICE_REASON, anchor.minusHours(3)));
    }

    private void logAssigned(EmergencyBed bed, EmergencyObservation observation, LocalDateTime changedAt) {
        logRepository.save(log(bed, EmergencyBedEventType.ASSIGNED,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.OCCUPIED,
                observation.getId(), null, changedAt));
    }

    private void logReleased(EmergencyBed bed, EmergencyObservation observation,
                             LocalDateTime changedAt, String reason) {
        logRepository.save(log(bed, EmergencyBedEventType.RELEASED,
                EmergencyBedDisplayStatus.OCCUPIED, EmergencyBedDisplayStatus.CLEANING,
                observation.getId(), reason, changedAt));
    }

    private void logCleaningCompleted(EmergencyBed bed, LocalDateTime changedAt) {
        logRepository.save(log(bed, EmergencyBedEventType.CLEANING_COMPLETED,
                EmergencyBedDisplayStatus.CLEANING, EmergencyBedDisplayStatus.AVAILABLE,
                null, null, changedAt));
    }

    private EmergencyBedStatusLog log(EmergencyBed bed, EmergencyBedEventType eventType,
                                      EmergencyBedDisplayStatus from, EmergencyBedDisplayStatus to,
                                      Long observationId, String reason, LocalDateTime changedAt) {
        EmergencyBedStatusLog log = new EmergencyBedStatusLog();
        log.setBedId(bed.getId());
        log.setSceneBedId(bed.getSceneBedId());
        log.setEventType(eventType);
        log.setFromStatus(from);
        log.setToStatus(to);
        log.setObservationId(observationId);
        log.setReason(reason);
        log.setChangedAt(changedAt);
        return log;
    }

    // ------------------------------------------------------------ 前置资源（缺失即拒绝启动）

    private Long requireNurseId() {
        User nurse = userRepository.findByUsername("nurse1")
                .orElseThrow(() -> new IllegalStateException("[6.2C] 缺少演示护士账号 nurse1，拒绝初始化演示数据"));
        return nurse.getId();
    }

    private Long requireDepartmentId(String name) {
        for (Department department : departmentRepository.findAll()) {
            if (name.equals(department.getName())) {
                return department.getId();
            }
        }
        throw new IllegalStateException("[6.2C] 缺少科室「" + name + "」，拒绝初始化演示数据");
    }

    private Long requireDoctorId(Long deptId, String deptName) {
        List<Doctor> doctors = new ArrayList<Doctor>(doctorRepository.findByDeptIdAndStatus(deptId, 1));
        doctors.sort(Comparator.comparing(Doctor::getId));
        if (doctors.isEmpty()) {
            throw new IllegalStateException("[6.2C] 科室「" + deptName + "」没有可用医生，拒绝初始化演示数据");
        }
        Doctor doctor = doctors.get(0);
        if (!deptId.equals(doctor.getDeptId())) {
            throw new IllegalStateException("[6.2C] 医生 " + doctor.getName() + " 不属于科室「" + deptName + "」");
        }
        return doctor.getId();
    }

    private Bed requireInternalEmptyBed(Long internalDeptId) {
        List<Bed> candidates = new ArrayList<Bed>(inpatientBedRepository.findByDeptIdOrderByBedNoAsc(internalDeptId));
        candidates.sort(Comparator.comparing(Bed::getBedNo));
        for (Bed bed : candidates) {
            if (INTERNAL_WARD_NAME.equals(bed.getWardName()) && bed.getStatus() == BedStatus.EMPTY) {
                return bed;
            }
        }
        throw new IllegalStateException("[6.2C] " + INTERNAL_WARD_NAME + " 没有空床，拒绝创建 " + ADMISSION_NO);
    }

    // ------------------------------------------------------------ 内部类型

    static class BedSpec {
        String bedNo;
        String sceneBedId;
        String sceneRoomId;
    }

    enum State {
        ABSENT, COMPLETE, PARTIAL, CONFLICT
    }

    static class Inspection {
        State state;
        final List<String> problems = new ArrayList<String>();
        final List<String> conflicts = new ArrayList<String>();
    }
}

/**
 * demo 演示数据启动器：{@code @Order(2)} 在 {@code DataSeeder}(@Order 1) 之后执行。
 *
 * <p>与 Seeder 分离，使集成测试可以只导入 Seeder Bean 手动触发事务，
 * 而不被迫在测试上下文启动时自动执行演示数据初始化。</p>
 */
@Component
@Profile("demo")
@ConditionalOnProperty(prefix = "app.demo-data", name = "enabled", havingValue = "true")
@Order(2)
class EmergencyBedDemoStartupRunner implements CommandLineRunner {

    private final EmergencyBedDemoSeeder seeder;

    EmergencyBedDemoStartupRunner(EmergencyBedDemoSeeder seeder) {
        this.seeder = seeder;
    }

    @Override
    public void run(String... args) {
        seeder.run();
    }
}
