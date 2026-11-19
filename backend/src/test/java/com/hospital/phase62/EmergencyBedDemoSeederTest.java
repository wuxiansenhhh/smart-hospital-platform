package com.hospital.phase62;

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
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.init.EmergencyBedDemoSeeder;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2C：demo profile 下 Seeder 的真实行为（独立 H2 hospital-demo）。
 *
 * <p>上下文启动时按 DataSeeder(@Order 1) → EmergencyBedDemoSeeder(@Order 2) 执行，
 * 首次启动应完成 ABSENT 初始化；后续用例验证 COMPLETE 幂等、OCCUPIED 推导、转住院关联，
 * 以及 PARTIAL / CONFLICT 的拒绝与零副作用。</p>
 */
@SpringBootTest
@ActiveProfiles("demo")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EmergencyBedDemoSeederTest {

    private static final String[] BED_NOS = {
            "OBS-29-01", "OBS-29-02", "OBS-29-03", "OBS-29-04",
            "OBS-30-01", "OBS-30-02", "OBS-30-03", "OBS-30-04",
            "OBS-31-01", "OBS-31-02", "OBS-31-03", "OBS-31-04",
            "OBS-32-01", "OBS-32-02", "OBS-32-03", "OBS-32-04"};
    private static final String[] CASE_BED_NOS = {
            "OBS-29-01", "OBS-29-02", "OBS-29-03", "OBS-29-04",
            "OBS-30-01", "OBS-31-01", "OBS-31-02", "OBS-31-04"};
    private static final ObservationStatus[] CASE_STATUS = {
            ObservationStatus.OBSERVING, ObservationStatus.OBSERVING, ObservationStatus.DISCHARGED,
            ObservationStatus.DISCHARGED, ObservationStatus.OBSERVING, ObservationStatus.OBSERVING,
            ObservationStatus.ADMITTED, ObservationStatus.OBSERVING};
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private EmergencyBedDemoSeeder seeder;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private EmergencyBedStatusLogRepository logRepository;
    @Autowired
    private PatientRepository patientRepository;
    @Autowired
    private EmergencyTriageRepository triageRepository;
    @Autowired
    private EmergencyVisitRepository visitRepository;
    @Autowired
    private EmergencyObservationRepository observationRepository;
    @Autowired
    private InpatientAdmissionRepository admissionRepository;
    @Autowired
    private BedRepository inpatientBedRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private DoctorRepository doctorRepository;

    @Test
    @Order(1)
    @DisplayName("ABSENT：首次启动完整初始化 16 床 / 8 组业务数据 / 14 条日志")
    void absentSeedsExpectedDataSet() {
        assertEquals(16, bedRepository.count(), "急诊床位应为 16 张");
        for (String bedNo : BED_NOS) {
            assertTrue(bedRepository.findByBedNo(bedNo).isPresent(), "缺少床位 " + bedNo);
        }
        assertEquals(8, patientRepository.findAll().stream()
                .filter(p -> p.getName() != null && p.getName().startsWith("演示患者-")).count(),
                "演示患者应为 8 名");

        for (int i = 1; i <= 8; i++) {
            String suffix = String.format("%03d", i);
            String idCard = "DEMO" + String.format("%014d", i);
            assertTrue(patientRepository.findByIdCard(idCard).isPresent(), "缺少身份证号 " + idCard);
            assertTrue(triageRepository.findByTriageNo("TRG-DEMO-" + suffix).isPresent(),
                    "缺少分诊 TRG-DEMO-" + suffix);
            assertTrue(visitRepository.findByVisitNo("ERV-DEMO-" + suffix).isPresent(),
                    "缺少就诊 ERV-DEMO-" + suffix);
            EmergencyObservation observation =
                    observationRepository.findByObsNo("OBS-DEMO-" + suffix).orElse(null);
            assertNotNull(observation, "缺少留观 OBS-DEMO-" + suffix);
            assertEquals(CASE_STATUS[i - 1], observation.getStatus(), "留观状态不符：" + suffix);
            if (CASE_STATUS[i - 1] == ObservationStatus.OBSERVING) {
                assertNotNull(observation.getActiveBedId(), "在观记录应占位：" + suffix);
                assertNotNull(observation.getActiveVisitId(), "在观记录应占位：" + suffix);
                assertNull(observation.getDischargeTime(), "在观记录不应有离观时间：" + suffix);
            } else {
                assertNull(observation.getActiveBedId(), "已结束记录应释放占位：" + suffix);
                assertNull(observation.getActiveVisitId(), "已结束记录应释放占位：" + suffix);
                assertNotNull(observation.getDischargeTime(), "已结束记录应有离观时间：" + suffix);
            }
            assertTrue(bedRepository.findByBedNo(CASE_BED_NOS[i - 1]).isPresent(),
                    "演示病例未使用预期床位：" + CASE_BED_NOS[i - 1]);
        }

        assertEquals(14, logRepository.count(), "状态日志应为 14 条");

        EmergencyBed outOfService = bedRepository.findByBedNo("OBS-30-02").orElse(null);
        assertNotNull(outOfService);
        assertEquals(EmergencyBedOperationalStatus.OUT_OF_SERVICE, outOfService.getOperationalStatus());
        assertEquals("床栏损坏待维修", outOfService.getStatusReason());

        Optional<EmergencyObservation> legacy = observationRepository.findAll().stream()
                .filter(o -> "留观-01".equals(o.getBedNo())).findFirst();
        assertTrue(legacy.isPresent(), "DataSeeder 的 留观-01 不应被改动");
        assertNull(legacy.get().getBedId(), "留观-01 必须保持 bedId=null");
    }

    @Test
    @Order(2)
    @DisplayName("COMPLETE：二次 run 零写入（整表快照逐字段一致）")
    void secondRunIsCompleteAndIdempotent() {
        long beds = bedRepository.count();
        long patients = patientRepository.count();
        long triages = triageRepository.count();
        long visits = visitRepository.count();
        long observations = observationRepository.count();
        long admissions = admissionRepository.count();
        long logs = logRepository.count();

        Map<String, String> before = snapshotAllTables();

        seeder.run();

        Map<String, String> after = snapshotAllTables();

        assertEquals(beds, bedRepository.count(), "床位行数不得变化");
        assertEquals(patients, patientRepository.count(), "患者行数不得变化");
        assertEquals(triages, triageRepository.count(), "分诊行数不得变化");
        assertEquals(visits, visitRepository.count(), "就诊行数不得变化");
        assertEquals(observations, observationRepository.count(), "留观行数不得变化");
        assertEquals(admissions, admissionRepository.count(), "住院行数不得变化");
        assertEquals(logs, logRepository.count(), "状态日志行数不得变化");
        assertEquals(14, logRepository.count(), "COMPLETE 不得重新生成状态日志");
        assertEquals(before, after,
                "COMPLETE 二次 run 必须零写入：任何字段、时间戳、占位键或状态日志发生变化都视为失败");
    }

    /**
     * 全表逐字段快照：覆盖 16 张急诊床位、全部患者 / 分诊 / 就诊 / 留观 / 住院 / 床位日志与住院床位，
     * 用于证明 COMPLETE 二次 run 不执行任何 INSERT / UPDATE / DELETE。
     */
    private Map<String, String> snapshotAllTables() {
        Map<String, String> snapshot = new LinkedHashMap<String, String>();
        for (EmergencyBed bed : bedRepository.findAll()) {
            snapshot.put("emergency_bed[" + bed.getBedNo() + "]", snapshotValue(
                    bed.getId(), bed.getBedNo(), bed.getBedType(), bed.getAreaCode(), bed.getSceneRoomId(),
                    bed.getSceneBedId(), bed.getOperationalStatus(), bed.getStatusReason(),
                    bed.getStatusChangedAt(), bed.getDemoData(), bed.getCreatedAt(), bed.getUpdatedAt()));
        }
        for (Patient patient : patientRepository.findAll()) {
            snapshot.put("patient[" + patient.getIdCard() + "]", snapshotValue(
                    patient.getId(), patient.getName(), patient.getGender(), patient.getIdCard(),
                    patient.getPhone(), patient.getBirthDate(), patient.getAddress(),
                    patient.getAllergyHistory(), patient.getPastHistory(), patient.getEcgFilePath(),
                    patient.getCreatedAt()));
        }
        for (EmergencyTriage triage : triageRepository.findAll()) {
            snapshot.put("emergency_triage[" + triage.getTriageNo() + "]", snapshotValue(
                    triage.getId(), triage.getTriageNo(), triage.getPatientId(), triage.getNurseId(),
                    triage.getChiefComplaint(), triage.getTemperature(), triage.getPulse(),
                    triage.getRespiration(), triage.getSystolic(), triage.getDiastolic(), triage.getSpo2(),
                    triage.getConsciousness(), triage.getTriageLevel(), triage.getGreenChannel(),
                    triage.getScore(), triage.getRationale(), triage.getTriageTime(), triage.getCreatedAt(),
                    triage.getPatientName(), triage.getNurseName(), triage.getVisitId()));
        }
        for (EmergencyVisit visit : visitRepository.findAll()) {
            snapshot.put("emergency_visit[" + visit.getVisitNo() + "]", snapshotValue(
                    visit.getId(), visit.getVisitNo(), visit.getTriageId(), visit.getPatientId(),
                    visit.getDoctorId(), visit.getTriageLevel(), visit.getStatus(),
                    visit.getChiefComplaint(), visit.getPresentIllness(), visit.getPastHistory(),
                    visit.getPhysicalExam(), visit.getDiagnosis(), visit.getTreatmentPlan(),
                    visit.getOutcome(), visit.getVisitTime(), visit.getDoctorTime(), visit.getEndTime(),
                    visit.getCreatedAt(), visit.getPatientName(), visit.getDoctorName(),
                    visit.getAge(), visit.getGender()));
        }
        for (EmergencyObservation observation : observationRepository.findAll()) {
            snapshot.put("emergency_observation[" + observation.getObsNo() + "]", snapshotValue(
                    observation.getId(), observation.getObsNo(), observation.getVisitId(),
                    observation.getPatientId(), observation.getBedNo(), observation.getBedId(),
                    observation.getActiveBedId(), observation.getActiveVisitId(), observation.getDemoData(),
                    observation.getObsDiagnosis(), observation.getObsProgress(), observation.getAdmitTime(),
                    observation.getDischargeTime(), observation.getStatus(),
                    observation.getDischargeDestination(), observation.getCreatedAt(),
                    observation.getPatientName()));
        }
        for (InpatientAdmission admission : admissionRepository.findAll()) {
            snapshot.put("inpatient_admission[" + admission.getAdmissionNo() + "]", snapshotValue(
                    admission.getId(), admission.getAdmissionNo(), admission.getPatientId(),
                    admission.getDeptId(), admission.getDoctorId(), admission.getBedId(),
                    admission.getAdmissionTime(), admission.getAdmissionDiagnosis(), admission.getDeposit(),
                    admission.getStatus(), admission.getDischargeTime(), admission.getDischargeDiagnosis(),
                    admission.getDischargeSummary(), admission.getCreatedAt(), admission.getPatientName(),
                    admission.getDeptName(), admission.getDoctorName(), admission.getBedNo(),
                    admission.getWardName()));
        }
        for (EmergencyBedStatusLog statusLog : logRepository.findAll()) {
            snapshot.put("emergency_bed_status_log[" + statusLog.getId() + "]", snapshotValue(
                    statusLog.getId(), statusLog.getBedId(), statusLog.getSceneBedId(),
                    statusLog.getEventType(), statusLog.getFromStatus(), statusLog.getToStatus(),
                    statusLog.getObservationId(), statusLog.getReason(), statusLog.getOperatorId(),
                    statusLog.getChangedAt()));
        }
        for (Bed bed : inpatientBedRepository.findAll()) {
            snapshot.put("bed[" + bed.getBedNo() + "]", snapshotValue(
                    bed.getId(), bed.getBedNo(), bed.getWardName(), bed.getDeptId(), bed.getDeptName(),
                    bed.getGenderLimit(), bed.getStatus(), bed.getOccupiedBy(), bed.getCreatedAt(),
                    bed.getPatientName()));
        }
        return snapshot;
    }

    private static String snapshotValue(Object... values) {
        StringBuilder builder = new StringBuilder();
        for (Object value : values) {
            builder.append(value).append('|');
        }
        return builder.toString();
    }

    @Test
    @Order(3)
    @DisplayName("OCCUPIED 由有效留观推导：5 张占用床在库中仍为 AVAILABLE")
    void occupiedIsDerivedNotPersisted() {
        String[] occupiedBeds = {"OBS-29-01", "OBS-29-02", "OBS-30-01", "OBS-31-01", "OBS-31-04"};
        for (String bedNo : occupiedBeds) {
            EmergencyBed bed = bedRepository.findByBedNo(bedNo).orElseThrow(AssertionError::new);
            assertEquals(EmergencyBedOperationalStatus.AVAILABLE, bed.getOperationalStatus(),
                    bedNo + " 数据库运营态必须为 AVAILABLE");
            assertTrue(observationRepository.findActiveByBedId(bed.getId()).isPresent(),
                    bedNo + " 应存在有效在观记录");
        }

        assertEquals(EmergencyBedOperationalStatus.CLEANING,
                bedRepository.findByBedNo("OBS-29-04").orElseThrow(AssertionError::new).getOperationalStatus());
        assertEquals(EmergencyBedOperationalStatus.OUT_OF_SERVICE,
                bedRepository.findByBedNo("OBS-30-02").orElseThrow(AssertionError::new).getOperationalStatus());
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE,
                bedRepository.findByBedNo("OBS-29-03").orElseThrow(AssertionError::new).getOperationalStatus());
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE,
                bedRepository.findByBedNo("OBS-31-02").orElseThrow(AssertionError::new).getOperationalStatus());

        assertFalse(observationRepository.findActiveByBedId(
                bedRepository.findByBedNo("OBS-29-04").orElseThrow(AssertionError::new).getId()).isPresent(),
                "CLEANING 床位不得存在有效留观记录");
        assertFalse(observationRepository.findActiveByBedId(
                bedRepository.findByBedNo("OBS-30-02").orElseThrow(AssertionError::new).getId()).isPresent(),
                "OUT_OF_SERVICE 床位不得存在有效留观记录");

        long available = bedRepository.findAll().stream()
                .filter(b -> b.getOperationalStatus() == EmergencyBedOperationalStatus.AVAILABLE).count();
        assertEquals(14, available, "AVAILABLE 数据库态应为 14 张（其中 5 张由留观推导为 OCCUPIED）");
        assertEquals(9, available - 5, "前端显示 AVAILABLE 应为 9 张");

        LocalDateTime now = LocalDateTime.now(Clock.system(ZONE));
        for (EmergencyObservation observation : observationRepository.findAll()) {
            assertTrue(!observation.getAdmitTime().isAfter(now), "入观时间不得落在未来");
            if (observation.getDischargeTime() != null) {
                assertTrue(!observation.getDischargeTime().isAfter(now), "离观时间不得落在未来");
                assertTrue(observation.getDischargeTime().isAfter(observation.getAdmitTime()),
                        "离观时间必须晚于入观时间");
            }
        }
    }

    @Test
    @Order(4)
    @DisplayName("ADM-DEMO-007 关联真实住院床位，医生与科室归属一致")
    void admissionIsLinkedToRealInpatientBed() {
        InpatientAdmission admission = admissionRepository.findAll().stream()
                .filter(a -> EmergencyBedDemoSeeder.ADMISSION_NO.equals(a.getAdmissionNo()))
                .findFirst().orElse(null);
        assertNotNull(admission, "缺少 " + EmergencyBedDemoSeeder.ADMISSION_NO);
        assertEquals(AdmissionStatus.ADMITTED, admission.getStatus());
        assertNotNull(admission.getBedId(), "住院记录必须关联真实住院床位");

        Patient patient007 = patientRepository.findByIdCard("DEMO00000000000007").orElseThrow(AssertionError::new);
        assertEquals(patient007.getId(), admission.getPatientId());

        Bed bed = inpatientBedRepository.findById(admission.getBedId()).orElse(null);
        assertNotNull(bed, "住院床位不存在");
        assertEquals(BedStatus.OCCUPIED, bed.getStatus(), "住院床位应为 OCCUPIED");
        assertEquals(patient007.getId(), bed.getOccupiedBy(), "住院床位应被演示患者-007 占用");
        assertEquals("内科一病区", bed.getWardName());

        Department dept = departmentRepository.findById(admission.getDeptId()).orElse(null);
        assertNotNull(dept);
        assertEquals("内科", dept.getName());

        Doctor doctor = doctorRepository.findById(admission.getDoctorId()).orElse(null);
        assertNotNull(doctor);
        assertEquals(admission.getDeptId(), doctor.getDeptId(), "住院医生必须属于内科");

        EmergencyVisit visit007 = visitRepository.findByVisitNo("ERV-DEMO-007").orElse(null);
        assertNotNull(visit007);
        assertEquals(doctor.getId(), visit007.getDoctorId(), "急诊就诊医生必须与住院医生一致");

        EmergencyObservation observation007 = observationRepository.findByObsNo("OBS-DEMO-007")
                .orElse(null);
        assertNotNull(observation007);
        assertEquals(ObservationStatus.ADMITTED, observation007.getStatus());
        assertEquals(bedRepository.findByBedNo("OBS-31-02").orElseThrow(AssertionError::new).getId(),
                observation007.getBedId());
    }

    @Test
    @Order(5)
    @Transactional
    @DisplayName("PARTIAL：删除一张床后拒绝启动，零新增 / 零更新 / 零删除")
    void partialIsRejectedWithZeroSideEffects() {
        long patients = patientRepository.count();
        long triages = triageRepository.count();
        long visits = visitRepository.count();
        long observations = observationRepository.count();
        long admissions = admissionRepository.count();
        long logs = logRepository.count();

        EmergencyBed bed = bedRepository.findByBedNo("OBS-32-04").orElseThrow(AssertionError::new);
        bedRepository.delete(bed);
        bedRepository.flush();

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> seeder.run());
        assertTrue(error.getMessage().contains("PARTIAL"), "应判定 PARTIAL，实际=" + error.getMessage());

        assertEquals(15, bedRepository.count(), "不得补写被删除的床位");
        assertEquals(patients, patientRepository.count(), "PARTIAL 不得新增患者");
        assertEquals(triages, triageRepository.count(), "PARTIAL 不得新增分诊");
        assertEquals(visits, visitRepository.count(), "PARTIAL 不得新增就诊");
        assertEquals(observations, observationRepository.count(), "PARTIAL 不得新增留观");
        assertEquals(admissions, admissionRepository.count(), "PARTIAL 不得新增住院");
        assertEquals(logs, logRepository.count(), "PARTIAL 不得新增或删除日志");
    }

    @Test
    @Order(6)
    @Transactional
    @DisplayName("CONFLICT：固定 bedNo 被非演示数据占用时拒绝启动且零副作用")
    void bedConflictIsRejectedWithZeroSideEffects() {
        long patients = patientRepository.count();
        long triages = triageRepository.count();
        long visits = visitRepository.count();
        long observations = observationRepository.count();
        long admissions = admissionRepository.count();
        long logs = logRepository.count();

        EmergencyBed bed = bedRepository.findByBedNo("OBS-32-04").orElseThrow(AssertionError::new);
        bed.setDemoData(Boolean.FALSE);
        bedRepository.saveAndFlush(bed);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> seeder.run());
        assertTrue(error.getMessage().contains("CONFLICT"), "应判定 CONFLICT，实际=" + error.getMessage());

        assertEquals(patients, patientRepository.count(), "CONFLICT 不得新增患者");
        assertEquals(triages, triageRepository.count(), "CONFLICT 不得新增分诊");
        assertEquals(visits, visitRepository.count(), "CONFLICT 不得新增就诊");
        assertEquals(observations, observationRepository.count(), "CONFLICT 不得新增留观");
        assertEquals(admissions, admissionRepository.count(), "CONFLICT 不得新增住院");
        assertEquals(logs, logRepository.count(), "CONFLICT 不得新增或删除日志");
    }

    @Test
    @Order(7)
    @Transactional
    @DisplayName("CONFLICT：目标床已被非演示在观记录占用（activeBedId 唯一键）时拒绝启动")
    void activeBedOccupancyConflictIsRejected() {
        EmergencyBed bed = bedRepository.findByBedNo("OBS-29-04").orElseThrow(AssertionError::new);

        Patient other = new Patient();
        other.setName("非演示患者");
        other.setGender(1);
        other.setIdCard("OTHER000000000001");
        patientRepository.saveAndFlush(other);

        EmergencyVisit otherVisit = new EmergencyVisit();
        otherVisit.setVisitNo("ERV-OTHER-001");
        otherVisit.setTriageId(triageRepository.findAll().get(0).getId());
        otherVisit.setPatientId(other.getId());
        otherVisit.setTriageLevel("III");
        otherVisit.setStatus(EmergencyVisitStatus.OBSERVING);
        otherVisit.setChiefComplaint("演示冲突用例");
        otherVisit.setVisitTime(LocalDateTime.now().minusHours(1));
        visitRepository.saveAndFlush(otherVisit);

        EmergencyObservation otherObservation = new EmergencyObservation();
        otherObservation.setObsNo("OBS-OTHER-001");
        otherObservation.setVisitId(otherVisit.getId());
        otherObservation.setPatientId(other.getId());
        otherObservation.setBedId(bed.getId());
        otherObservation.setBedNo(bed.getBedNo());
        otherObservation.setAdmitTime(LocalDateTime.now().minusHours(1));
        otherObservation.setStatus(ObservationStatus.OBSERVING);
        otherObservation.setDemoData(Boolean.FALSE);
        otherObservation.markActive();
        observationRepository.saveAndFlush(otherObservation);

        long beds = bedRepository.count();
        long patients = patientRepository.count();
        long triages = triageRepository.count();
        long visits = visitRepository.count();
        long observations = observationRepository.count();
        long admissions = admissionRepository.count();
        long logs = logRepository.count();

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> seeder.run());
        assertTrue(error.getMessage().contains("CONFLICT"), "应判定 CONFLICT，实际=" + error.getMessage());

        assertEquals(beds, bedRepository.count(), "CONFLICT 不得新增床位");
        assertEquals(patients, patientRepository.count(), "CONFLICT 不得新增患者");
        assertEquals(triages, triageRepository.count(), "CONFLICT 不得新增分诊");
        assertEquals(visits, visitRepository.count(), "CONFLICT 不得新增就诊");
        assertEquals(observations, observationRepository.count(), "CONFLICT 不得新增留观");
        assertEquals(admissions, admissionRepository.count(), "CONFLICT 不得新增住院");
        assertEquals(logs, logRepository.count(), "CONFLICT 不得新增或删除日志");
    }

    @Test
    @Order(8)
    @Transactional
    @DisplayName("CONFLICT：ADM-DEMO-007 指向其他患者时拒绝启动且零副作用")
    void admissionConflictIsRejectedWithZeroSideEffects() {
        InpatientAdmission original = admissionRepository.findAll().stream()
                .filter(a -> EmergencyBedDemoSeeder.ADMISSION_NO.equals(a.getAdmissionNo()))
                .findFirst().orElseThrow(AssertionError::new);
        Patient other = patientRepository.findAll().stream()
                .filter(p -> !String.valueOf(p.getIdCard()).startsWith("DEMO"))
                .findFirst().orElseThrow(AssertionError::new);

        long beds = bedRepository.count();
        long patients = patientRepository.count();
        long triages = triageRepository.count();
        long visits = visitRepository.count();
        long observations = observationRepository.count();
        long admissions = admissionRepository.count();
        long logs = logRepository.count();

        admissionRepository.delete(original);
        admissionRepository.flush();
        InpatientAdmission conflict = new InpatientAdmission();
        conflict.setAdmissionNo(EmergencyBedDemoSeeder.ADMISSION_NO);
        conflict.setPatientId(other.getId());
        conflict.setDeptId(original.getDeptId());
        conflict.setDoctorId(original.getDoctorId());
        conflict.setBedId(original.getBedId());
        conflict.setAdmissionTime(original.getAdmissionTime());
        conflict.setAdmissionDiagnosis(original.getAdmissionDiagnosis());
        conflict.setDeposit(original.getDeposit());
        conflict.setStatus(original.getStatus());
        admissionRepository.save(conflict);
        admissionRepository.flush();

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> seeder.run());
        assertTrue(error.getMessage().contains("CONFLICT"), "应判定 CONFLICT，实际=" + error.getMessage());

        assertEquals(beds, bedRepository.count(), "CONFLICT 不得新增床位");
        assertEquals(patients, patientRepository.count(), "CONFLICT 不得新增患者");
        assertEquals(triages, triageRepository.count(), "CONFLICT 不得新增分诊");
        assertEquals(visits, visitRepository.count(), "CONFLICT 不得新增就诊");
        assertEquals(observations, observationRepository.count(), "CONFLICT 不得新增留观");
        assertEquals(admissions, admissionRepository.count(), "CONFLICT 不得新增住院");
        assertEquals(logs, logRepository.count(), "CONFLICT 不得新增或删除日志");
    }

    @Test
    @Order(9)
    @DisplayName("时间锚点：06:00 回退到前一天 08:00，09:00 使用当天 08:00")
    void anchorRespectsBusinessTimeZone() {
        Clock earlyMorning = Clock.fixed(Instant.parse("2026-11-17T22:00:00Z"), ZONE);
        LocalDateTime earlyAnchor = EmergencyBedDemoSeeder.anchorFor(earlyMorning);
        assertEquals(LocalDate.of(2026, 11, 17).atTime(8, 0), earlyAnchor,
                "06:00 未到当天 08:00，锚点应回退一天");
        assertFalse(earlyAnchor.isAfter(LocalDateTime.now(earlyMorning)));

        Clock dayTime = Clock.fixed(Instant.parse("2026-11-17T01:00:00Z"), ZONE);
        LocalDateTime dayAnchor = EmergencyBedDemoSeeder.anchorFor(dayTime);
        assertEquals(LocalDate.of(2026, 11, 17).atTime(8, 0), dayAnchor,
                "09:00 已过当天 08:00，锚点应为当天 08:00");
        assertFalse(dayAnchor.isAfter(LocalDateTime.now(dayTime)));
    }

    @Test
    @Order(10)
    @DisplayName("8 组 Patient → Triage → Visit → Observation 关联闭合")
    void caseRelationsAreClosed() {
        for (int i = 1; i <= 8; i++) {
            String suffix = String.format("%03d", i);
            Patient patient = patientRepository.findByIdCard("DEMO" + String.format("%014d", i))
                    .orElseThrow(AssertionError::new);
            EmergencyTriage triage = triageRepository.findByTriageNo("TRG-DEMO-" + suffix)
                    .orElseThrow(AssertionError::new);
            EmergencyVisit visit = visitRepository.findByVisitNo("ERV-DEMO-" + suffix)
                    .orElseThrow(AssertionError::new);
            EmergencyObservation observation = observationRepository.findByObsNo("OBS-DEMO-" + suffix)
                    .orElseThrow(AssertionError::new);

            assertEquals(patient.getId(), triage.getPatientId(), "分诊患者关联错误：" + suffix);
            assertEquals(patient.getId(), visit.getPatientId(), "就诊患者关联错误：" + suffix);
            assertEquals(triage.getId(), visit.getTriageId(), "就诊未关联分诊：" + suffix);
            assertEquals(patient.getId(), observation.getPatientId(), "留观患者关联错误：" + suffix);
            assertEquals(visit.getId(), observation.getVisitId(), "留观未关联就诊：" + suffix);
            assertEquals(CASE_BED_NOS[i - 1], observation.getBedNo(), "留观床号错误：" + suffix);
        }
    }

    @Test
    @Order(11)
    @DisplayName("14 条状态日志逐条核对")
    void statusLogsAreExpected() {
        assertEquals(14, logRepository.count());
        String[] oneAssigned = {"OBS-29-01", "OBS-29-02", "OBS-30-01", "OBS-31-01", "OBS-31-04"};
        for (String bedNo : oneAssigned) {
            assertEvents(bedNo, EmergencyBedEventType.ASSIGNED);
        }
        assertEvents("OBS-29-04", EmergencyBedEventType.ASSIGNED, EmergencyBedEventType.RELEASED);
        assertEvents("OBS-29-03", EmergencyBedEventType.ASSIGNED, EmergencyBedEventType.RELEASED,
                EmergencyBedEventType.CLEANING_COMPLETED);
        assertEvents("OBS-31-02", EmergencyBedEventType.ASSIGNED, EmergencyBedEventType.RELEASED,
                EmergencyBedEventType.CLEANING_COMPLETED);
        assertEvents("OBS-30-02", EmergencyBedEventType.OUT_OF_SERVICE);
        assertEquals(11, logRepository.findAll().stream()
                .filter(l -> l.getObservationId() != null).count(),
                "ASSIGNED / RELEASED 日志应关联留观记录：5 + 2 + 2 + 2 = 11 条");
    }

    private void assertEvents(String bedNo, EmergencyBedEventType... expected) {
        EmergencyBed bed = bedRepository.findByBedNo(bedNo).orElseThrow(AssertionError::new);
        List<EmergencyBedStatusLog> logs = logRepository.findByBedIdOrderByChangedAtAsc(bed.getId());
        assertEquals(expected.length, logs.size(), bedNo + " 状态日志条数不符");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], logs.get(i).getEventType(),
                    bedNo + " 第 " + (i + 1) + " 条日志事件不符");
        }
    }
}
