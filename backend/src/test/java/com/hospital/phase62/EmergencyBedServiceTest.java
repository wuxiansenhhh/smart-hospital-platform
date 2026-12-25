package com.hospital.phase62;

import com.hospital.common.BusinessConflictException;
import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.dto.ObservationAdmitRequest;
import com.hospital.dto.ObservationRequest;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.service.EmergencyBedService;
import com.hospital.service.EmergencyBedStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第二批：床位关联入观业务。
 */
@DataJpaTest
@Import({EmergencyBedService.class, EmergencyBedStateService.class})
class EmergencyBedServiceTest {

    private static final Long OPERATOR_ID = 7001L;

    @Autowired
    private EmergencyBedService bedService;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private EmergencyObservationRepository observationRepository;
    @Autowired
    private EmergencyBedStatusLogRepository logRepository;
    @Autowired
    private EmergencyVisitRepository visitRepository;
    @Autowired
    private EmergencyTriageRepository triageRepository;
    @Autowired
    private PatientRepository patientRepository;

    private Patient patient;
    private EmergencyVisit visit;
    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        patient = createPatient("测试患者", "110101199001010001", 1);
        visit = createVisit(patient, "VISIT-001", EmergencyVisitStatus.IN_TREATMENT);
        bed = createBed("OBS-88-01", "b88-01", EmergencyBedOperationalStatus.AVAILABLE);
    }

    @Test
    @DisplayName("正常入观：床位、就诊、日志与 active 占位全部正确")
    void admitSucceeds() {
        EmergencyObservation obs = bedService.admitObservation(
                "b88-01", visit.getId(), "急性胃肠炎", "补液观察", OPERATOR_ID);

        assertNotNull(obs.getId());
        assertEquals(visit.getId(), obs.getVisitId());
        assertEquals(patient.getId(), obs.getPatientId());
        assertEquals(bed.getId(), obs.getBedId());
        assertEquals("OBS-88-01", obs.getBedNo());
        assertEquals(bed.getId(), obs.getActiveBedId());
        assertEquals(visit.getId(), obs.getActiveVisitId());
        assertEquals(ObservationStatus.OBSERVING, obs.getStatus());
        assertFalse(obs.getDemoData(), "非 DEMO 患者不得标记为演示数据");

        EmergencyVisit reloadedVisit = visitRepository.findById(visit.getId()).get();
        assertEquals(EmergencyVisitStatus.OBSERVING, reloadedVisit.getStatus());
        assertEquals(VisitOutcome.OBSERVATION, reloadedVisit.getOutcome());

        EmergencyBed reloadedBed = bedRepository.findById(bed.getId()).get();
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, reloadedBed.getOperationalStatus(),
                "OCCUPIED 是展示态，不得写入 operational_status");
        assertNull(reloadedBed.getStatusReason());

        assertEquals(1, logRepository.count());
        assertEquals(EmergencyBedEventType.ASSIGNED, logRepository.findAll().get(0).getEventType());
        assertEquals(EmergencyBedDisplayStatus.AVAILABLE, logRepository.findAll().get(0).getFromStatus());
        assertEquals(EmergencyBedDisplayStatus.OCCUPIED, logRepository.findAll().get(0).getToStatus());
        assertEquals(obs.getId(), logRepository.findAll().get(0).getObservationId());
        assertEquals(OPERATOR_ID, logRepository.findAll().get(0).getOperatorId());
    }

    @Test
    @DisplayName("DEMO 患者的新留观由服务端标记 demoData=true")
    void demoPatientObservationIsMarkedDemo() {
        Patient demoPatient = createPatient("演示患者-099", "DEMO00000000000099", 2);
        EmergencyVisit demoVisit = createVisit(demoPatient, "VISIT-DEMO", EmergencyVisitStatus.WAITING);

        EmergencyObservation obs = bedService.admitObservation(
                "b88-01", demoVisit.getId(), "演示诊断", null, OPERATOR_ID);

        assertTrue(obs.getDemoData());
    }

    @Test
    @DisplayName("不存在的就诊 → 404，且零副作用")
    void rejectsUnknownVisit() {
        assertNoSideEffectAfterRejection(() -> bedService.admitObservation(
                "b88-01", -1L, "诊断", null, OPERATOR_ID), 404);
    }

    @Test
    @DisplayName("不存在的 sceneBedId → 404")
    void rejectsUnknownBed() {
        assertThrows(BusinessException.class, () -> bedService.admitObservation(
                "b-does-not-exist", visit.getId(), "诊断", null, OPERATOR_ID));
        assertEquals(EmergencyVisitStatus.IN_TREATMENT,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertEquals(0, observationRepository.count());
    }

    @Test
    @DisplayName("已 COMPLETED 的就诊 → 409")
    void rejectsCompletedVisit() {
        visit.setStatus(EmergencyVisitStatus.COMPLETED);
        visitRepository.save(visit);

        assertNoSideEffectAfterRejection(() -> bedService.admitObservation(
                "b88-01", visit.getId(), "诊断", null, OPERATOR_ID), 409);
    }

    @Test
    @DisplayName("已 OBSERVING 的就诊重复入观 → 409")
    void rejectsAlreadyObservingVisit() {
        bedService.admitObservation("b88-01", visit.getId(), "诊断", null, OPERATOR_ID);
        EmergencyBed another = createBed("OBS-88-02", "b88-02", EmergencyBedOperationalStatus.AVAILABLE);

        assertThrows(BusinessConflictException.class, () -> bedService.admitObservation(
                "b88-02", visit.getId(), "诊断", null, OPERATOR_ID));

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count());
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE,
                bedRepository.findById(another.getId()).get().getOperationalStatus());
    }

    @Test
    @DisplayName("CLEANING / OUT_OF_SERVICE 床位 → 409，且不写日志")
    void rejectsNonAvailableBed() {
        bed.setOperationalStatus(EmergencyBedOperationalStatus.CLEANING);
        bedRepository.save(bed);
        assertNoSideEffectAfterRejection(() -> bedService.admitObservation(
                "b88-01", visit.getId(), "诊断", null, OPERATOR_ID), 409);

        bed.setOperationalStatus(EmergencyBedOperationalStatus.OUT_OF_SERVICE);
        bed.setStatusReason("维修");
        bedRepository.save(bed);
        assertNoSideEffectAfterRejection(() -> bedService.admitObservation(
                "b88-01", visit.getId(), "诊断", null, OPERATOR_ID), 409);
    }

    @Test
    @DisplayName("床位已被其他就诊占用 → 409")
    void rejectsOccupiedBed() {
        Patient other = createPatient("其他患者", "110101199002020002", 1);
        EmergencyVisit otherVisit = createVisit(other, "VISIT-002", EmergencyVisitStatus.IN_TREATMENT);
        bedService.admitObservation("b88-01", otherVisit.getId(), "诊断", null, OPERATOR_ID);

        assertThrows(BusinessConflictException.class, () -> bedService.admitObservation(
                "b88-01", visit.getId(), "诊断", null, OPERATOR_ID));

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count());
        assertEquals(EmergencyVisitStatus.IN_TREATMENT,
                visitRepository.findById(visit.getId()).get().getStatus());
    }

    @Test
    @DisplayName("就诊已有其他有效留观 → 409")
    void rejectsVisitWithOtherActiveObservation() {
        // 直接构造「Visit 状态正常但仍存在有效留观」的不一致前置条件，
        // 验证 Service 不依赖 Visit.status 作为唯一防线。
        EmergencyObservation existing = new EmergencyObservation();
        existing.setObsNo("OBS-LEGACY-ACTIVE");
        existing.setVisitId(visit.getId());
        existing.setPatientId(patient.getId());
        existing.setBedId(bed.getId());
        existing.setBedNo(bed.getBedNo());
        existing.setStatus(ObservationStatus.OBSERVING);
        existing.markActive();
        observationRepository.save(existing);

        EmergencyBed otherBed = createBed("OBS-88-03", "b88-03", EmergencyBedOperationalStatus.AVAILABLE);

        assertThrows(BusinessConflictException.class, () -> bedService.admitObservation(
                "b88-03", visit.getId(), "诊断", null, OPERATOR_ID));

        assertEquals(1, observationRepository.count());
        assertEquals(0, logRepository.count(), "拒绝路径不得写状态日志");
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE,
                bedRepository.findById(otherBed.getId()).get().getOperationalStatus());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isPresent());
    }

    @Test
    @DisplayName("缺少认证操作人 → 在写入前拒绝")
    void rejectsMissingOperator() {
        assertNoSideEffectAfterRejection(() -> bedService.admitObservation(
                "b88-01", visit.getId(), "诊断", null, null), 401);
    }

    @Test
    @DisplayName("client DTO 不包含患者、床位、operatorId、demoData 等可信业务字段")
    void newRequestDtoExposesNoTrustedFields() {
        List<String> fields = Arrays.stream(ObservationAdmitRequest.class.getDeclaredFields())
                .map(Field::getName).collect(Collectors.toList());
        assertEquals(3, fields.size());
        assertTrue(fields.contains("visitId"));
        assertTrue(fields.contains("obsDiagnosis"));
        assertTrue(fields.contains("obsProgress"));
        assertFalse(fields.contains("patientId"));
        assertFalse(fields.contains("operatorId"));
        assertFalse(fields.contains("bedId"));
        assertFalse(fields.contains("demoData"));
    }

    @Test
    @DisplayName("旧 DTO 同样不携带患者身份，患者一律来自真实 Visit")
    void legacyRequestDtoExposesNoPatientField() {
        List<String> fields = Arrays.stream(ObservationRequest.class.getDeclaredFields())
                .map(Field::getName).collect(Collectors.toList());
        assertFalse(fields.contains("patientId"));
        assertFalse(fields.contains("operatorId"));
        assertFalse(fields.contains("demoData"));
    }

    // ---------- fixtures ----------

    private Patient createPatient(String name, String idCard, int gender) {
        Patient p = new Patient();
        p.setName(name);
        p.setIdCard(idCard);
        p.setGender(gender);
        return patientRepository.save(p);
    }

    private EmergencyVisit createVisit(Patient p, String visitNo, EmergencyVisitStatus status) {
        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-" + visitNo);
        triage.setPatientId(p.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("测试主诉");
        triage.setTriageLevel(TriageLevel.III);
        triageRepository.save(triage);

        EmergencyVisit v = new EmergencyVisit();
        v.setVisitNo(visitNo);
        v.setTriageId(triage.getId());
        v.setPatientId(p.getId());
        v.setTriageLevel("III");
        v.setStatus(status);
        return visitRepository.save(v);
    }

    private EmergencyBed createBed(String bedNo, String sceneBedId, EmergencyBedOperationalStatus status) {
        EmergencyBed b = new EmergencyBed();
        b.setBedNo(bedNo);
        b.setSceneBedId(sceneBedId);
        b.setSceneRoomId("f1-r88");
        b.setOperationalStatus(status);
        return bedRepository.save(b);
    }

    private void assertNoSideEffectAfterRejection(Runnable action, int expectedCode) {
        long obsBefore = observationRepository.count();
        long logsBefore = logRepository.count();
        EmergencyVisitStatus visitBefore = visitRepository.findById(visit.getId()).get().getStatus();
        EmergencyBedOperationalStatus bedBefore = bedRepository.findById(bed.getId()).get().getOperationalStatus();

        BusinessException ex = assertThrows(BusinessException.class, action::run);
        assertEquals(expectedCode, ex.getCode());

        assertEquals(obsBefore, observationRepository.count());
        assertEquals(logsBefore, logRepository.count());
        assertEquals(visitBefore, visitRepository.findById(visit.getId()).get().getStatus());
        assertEquals(bedBefore, bedRepository.findById(bed.getId()).get().getOperationalStatus());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isEmpty());
    }
}
