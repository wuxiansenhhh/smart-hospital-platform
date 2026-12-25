package com.hospital.phase62;

import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.dto.ObservationRequest;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.service.EmergencyBedService;
import com.hospital.service.EmergencyBedStateService;
import com.hospital.service.EmergencyRescueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第二批：旧留观入口兼容适配器。
 */
@DataJpaTest
@Import({EmergencyRescueService.class, EmergencyBedService.class, EmergencyBedStateService.class})
class EmergencyLegacyObservationAdapterTest {

    private static final Long OPERATOR_ID = 7004L;

    @Autowired
    private EmergencyRescueService rescueService;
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

    private EmergencyVisit visit;
    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        Patient patient = new Patient();
        patient.setName("旧入口患者");
        patient.setIdCard("110101199005050005");
        patient.setGender(1);
        patient = patientRepository.save(patient);

        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-LEGACY");
        triage.setPatientId(patient.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("测试主诉");
        triage.setTriageLevel(TriageLevel.III);
        triage = triageRepository.save(triage);

        visit = new EmergencyVisit();
        visit.setVisitNo("VISIT-LEGACY");
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel("III");
        visit.setStatus(EmergencyVisitStatus.IN_TREATMENT);
        visit.setDiagnosis("急性阑尾炎");
        visit = visitRepository.save(visit);

        bed = new EmergencyBed();
        bed.setBedNo("OBS-66-01");
        bed.setSceneBedId("b66-01");
        bed.setSceneRoomId("f1-r66");
        bed = bedRepository.save(bed);
    }

    @Test
    @DisplayName("有效 bedNo：委托统一入观，生成 bedId 关联记录与一条 ASSIGNED 日志")
    void validBedNoDelegatesToUnifiedService() {
        EmergencyObservation obs = rescueService.admit(request("OBS-66-01", "留观诊断"), OPERATOR_ID);

        assertNotNull(obs.getId());
        assertEquals(bed.getId(), obs.getBedId(), "旧入口不得再创建 bedId=null 的记录");
        assertEquals(visit.getId(), obs.getActiveVisitId());
        assertEquals(bed.getId(), obs.getActiveBedId());
        assertEquals(EmergencyVisitStatus.OBSERVING,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertEquals(1, logRepository.count());
        assertEquals(obs.getId(), logRepository.findAll().get(0).getObservationId());
    }

    @Test
    @DisplayName("诊断缺省时沿用就诊诊断，保持旧行为")
    void blankDiagnosisFallsBackToVisitDiagnosis() {
        EmergencyObservation obs = rescueService.admit(request("OBS-66-01", null), OPERATOR_ID);
        assertEquals("急性阑尾炎", obs.getObsDiagnosis());
    }

    @Test
    @DisplayName("bedNo 不存在对应床位：拒绝，且不得降级为无床位留观")
    void unknownBedNoIsRejected() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> rescueService.admit(request("OBS-NOT-EXIST", "诊断"), OPERATOR_ID));

        assertEquals(400, ex.getCode());
        assertEquals(0, observationRepository.count());
        assertEquals(0, logRepository.count());
        assertEquals(EmergencyVisitStatus.IN_TREATMENT,
                visitRepository.findById(visit.getId()).get().getStatus());
    }

    @Test
    @DisplayName("缺少 bedNo：拒绝，不允许创建无床位留观")
    void missingBedNoIsRejected() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> rescueService.admit(request("  ", "诊断"), OPERATOR_ID));

        assertEquals(400, ex.getCode());
        assertEquals(0, observationRepository.count());
    }

    @Test
    @DisplayName("旧入口重复调用：第二次 409，日志不重复")
    void duplicateLegacyCallIsConflict() {
        rescueService.admit(request("OBS-66-01", "诊断"), OPERATOR_ID);

        assertThrows(BusinessException.class,
                () -> rescueService.admit(request("OBS-66-01", "诊断"), OPERATOR_ID));

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isPresent());
    }

    private ObservationRequest request(String bedNo, String diagnosis) {
        ObservationRequest req = new ObservationRequest();
        req.setVisitId(visit.getId());
        req.setBedNo(bedNo);
        req.setObsDiagnosis(diagnosis);
        req.setObsProgress("病程");
        return req;
    }
}
