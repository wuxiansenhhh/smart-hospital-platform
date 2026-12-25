package com.hospital.phase62;

import com.hospital.common.BusinessConflictException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.domain.enums.VisitOutcome;
import com.hospital.dto.EmergencyVisitCompleteRequest;
import com.hospital.dto.RescueRequest;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyRescueRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.service.EmergencyBedService;
import com.hospital.service.EmergencyBedStateService;
import com.hospital.service.EmergencyRescueService;
import com.hospital.service.EmergencyService;
import com.hospital.service.InpatientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第二批：Visit 状态修改入口的并发保护与业务拦截。
 */
@DataJpaTest
@Import({EmergencyService.class, EmergencyRescueService.class,
        EmergencyBedService.class, EmergencyBedStateService.class, InpatientService.class})
class EmergencyVisitStateProtectionTest {

    private static final Long OPERATOR_ID = 7005L;

    @Autowired
    private EmergencyService emergencyService;
    @Autowired
    private EmergencyRescueService rescueService;
    @Autowired
    private EmergencyBedService bedService;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private EmergencyObservationRepository observationRepository;
    @Autowired
    private EmergencyRescueRepository rescueRepository;
    @Autowired
    private EmergencyVisitRepository visitRepository;
    @Autowired
    private EmergencyTriageRepository triageRepository;
    @Autowired
    private PatientRepository patientRepository;
    @Autowired
    private InpatientAdmissionRepository admissionRepository;

    private EmergencyVisit visit;
    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        Patient patient = new Patient();
        patient.setName("状态保护患者");
        patient.setIdCard("110101199006060006");
        patient.setGender(1);
        patient = patientRepository.save(patient);

        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-STATE");
        triage.setPatientId(patient.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("测试主诉");
        triage.setTriageLevel(TriageLevel.III);
        triage = triageRepository.save(triage);

        visit = new EmergencyVisit();
        visit.setVisitNo("VISIT-STATE");
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel("III");
        visit.setStatus(EmergencyVisitStatus.IN_TREATMENT);
        visit = visitRepository.save(visit);

        bed = new EmergencyBed();
        bed.setBedNo("OBS-55-01");
        bed.setSceneBedId("b55-01");
        bed.setSceneRoomId("f1-r55");
        bed = bedRepository.save(bed);
    }

    @Test
    @DisplayName("complete：存在有效留观 → 409，零副作用，不自动离观")
    void completeRejectsActiveObservation() {
        bedService.admitObservation("b55-01", visit.getId(), "诊断", null, OPERATOR_ID);

        EmergencyVisitCompleteRequest req = new EmergencyVisitCompleteRequest();
        req.setVisitId(visit.getId());
        req.setOutcome(VisitOutcome.HOME);

        assertThrows(BusinessConflictException.class, () -> emergencyService.complete(req));

        EmergencyVisit reloaded = visitRepository.findById(visit.getId()).get();
        assertEquals(EmergencyVisitStatus.OBSERVING, reloaded.getStatus());
        assertNull(reloaded.getEndTime());
        assertEquals(ObservationStatus.OBSERVING, observationRepository.findActiveByVisitId(visit.getId())
                .get().getStatus());
        assertEquals(1, observationRepository.count());
    }

    @Test
    @DisplayName("complete：无有效留观时保持原有完成流程")
    void completeWorksWithoutObservation() {
        EmergencyVisitCompleteRequest req = new EmergencyVisitCompleteRequest();
        req.setVisitId(visit.getId());
        req.setOutcome(VisitOutcome.HOME);

        EmergencyVisit completed = emergencyService.complete(req);

        assertEquals(EmergencyVisitStatus.COMPLETED, completed.getStatus());
        assertEquals(VisitOutcome.HOME, completed.getOutcome());
    }

    @Test
    @DisplayName("transferToInpatient：存在有效留观 → 409，不创建住院记录")
    void transferRejectsActiveObservation() {
        bedService.admitObservation("b55-01", visit.getId(), "诊断", null, OPERATOR_ID);
        long admissionsBefore = admissionRepository.count();

        assertThrows(BusinessConflictException.class,
                () -> emergencyService.transferToInpatient(visit.getId(), 1L, 1L, 1L, OPERATOR_ID));

        assertEquals(admissionsBefore, admissionRepository.count(), "不得留下未关闭留观的住院记录");
        assertEquals(EmergencyVisitStatus.OBSERVING,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isPresent());
    }

    @Test
    @DisplayName("receive：留观中的就诊 → 409，状态不被覆盖")
    void receiveRejectsObservingVisit() {
        bedService.admitObservation("b55-01", visit.getId(), "诊断", null, OPERATOR_ID);

        assertThrows(BusinessConflictException.class,
                () -> emergencyService.receive(visit.getId(), 88L));

        EmergencyVisit reloaded = visitRepository.findById(visit.getId()).get();
        assertEquals(EmergencyVisitStatus.OBSERVING, reloaded.getStatus());
        assertNull(reloaded.getDoctorTime());
    }

    @Test
    @DisplayName("receive：已结束的就诊 → 409")
    void receiveRejectsCompletedVisit() {
        visit.setStatus(EmergencyVisitStatus.COMPLETED);
        visitRepository.save(visit);

        assertThrows(BusinessConflictException.class,
                () -> emergencyService.receive(visit.getId(), 88L));
    }

    @Test
    @DisplayName("startRescue：留观中的就诊 → 409，不创建抢救记录")
    void startRescueRejectsObservingVisit() {
        bedService.admitObservation("b55-01", visit.getId(), "诊断", null, OPERATOR_ID);
        long rescuesBefore = rescueRepository.count();

        RescueRequest req = new RescueRequest();
        req.setVisitId(visit.getId());

        assertThrows(BusinessConflictException.class, () -> rescueService.startRescue(req));

        assertEquals(rescuesBefore, rescueRepository.count());
        assertEquals(EmergencyVisitStatus.OBSERVING,
                visitRepository.findById(visit.getId()).get().getStatus());
    }

    @Test
    @DisplayName("startRescue：已结束的就诊 → 409")
    void startRescueRejectsCompletedVisit() {
        visit.setStatus(EmergencyVisitStatus.COMPLETED);
        visitRepository.save(visit);
        long rescuesBefore = rescueRepository.count();

        RescueRequest req = new RescueRequest();
        req.setVisitId(visit.getId());

        assertThrows(BusinessConflictException.class, () -> rescueService.startRescue(req));
        assertEquals(rescuesBefore, rescueRepository.count());
    }
}
