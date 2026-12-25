package com.hospital.phase62;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyVisitStatus;
import com.hospital.domain.enums.TriageLevel;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.service.EmergencyBedService;
import com.hospital.service.EmergencyBedStateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

/**
 * 6.2D 第二批：床位日志写入失败时，留观与就诊状态必须一起回滚。
 */
@DataJpaTest
@Import(EmergencyBedService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedAdmissionLogFailureTest {

    @MockBean
    private EmergencyBedStateService bedStateService;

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

    private EmergencyVisit visit;
    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        Patient patient = new Patient();
        patient.setName("日志失败患者");
        patient.setIdCard("110101199004040004");
        patient.setGender(1);
        patient = patientRepository.save(patient);

        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-LOGFAIL");
        triage.setPatientId(patient.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("测试主诉");
        triage.setTriageLevel(TriageLevel.III);
        triage = triageRepository.save(triage);

        visit = new EmergencyVisit();
        visit.setVisitNo("VISIT-LOGFAIL");
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel("III");
        visit.setStatus(EmergencyVisitStatus.IN_TREATMENT);
        visit = visitRepository.save(visit);

        bed = new EmergencyBed();
        bed.setBedNo("OBS-76-01");
        bed.setSceneBedId("b76-01");
        bed.setSceneRoomId("f1-r76");
        bed = bedRepository.save(bed);
    }

    @AfterEach
    void tearDown() {
        logRepository.deleteAll();
        observationRepository.deleteAll();
        visitRepository.deleteAll();
        triageRepository.deleteAll();
        bedRepository.deleteAll();
        patientRepository.deleteAll();
    }

    @Test
    @DisplayName("写状态日志抛异常：留观与就诊状态一并回滚")
    void logFailureRollsBackObservationAndVisit() {
        Mockito.doThrow(new IllegalStateException("log write failed"))
                .when(bedStateService).recordTransition(any(EmergencyBed.class),
                        any(EmergencyBedEventType.class), any(), any(), any(), any(), any(), any());

        assertThrows(IllegalStateException.class, () -> bedService.admitObservation(
                "b76-01", visit.getId(), "诊断", null, 7003L));

        assertEquals(0, observationRepository.count());
        assertEquals(0, logRepository.count());
        assertEquals(EmergencyVisitStatus.IN_TREATMENT,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isEmpty());
    }
}
