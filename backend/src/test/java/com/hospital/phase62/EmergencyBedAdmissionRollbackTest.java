package com.hospital.phase62;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第二批：入观事务回滚（真实状态服务，外层事务异常）。
 *
 * <p>关闭测试事务，使 Service 的 @Transactional 代理与真实提交/回滚边界生效。</p>
 */
@DataJpaTest
@Import({EmergencyBedService.class, EmergencyBedStateService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedAdmissionRollbackTest {

    private static final Long OPERATOR_ID = 7002L;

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
    @Autowired
    private PlatformTransactionManager transactionManager;

    private EmergencyVisit visit;
    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        Patient patient = new Patient();
        patient.setName("回滚患者");
        patient.setIdCard("110101199003030003");
        patient.setGender(1);
        patient = patientRepository.save(patient);

        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-ROLLBACK");
        triage.setPatientId(patient.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("测试主诉");
        triage.setTriageLevel(TriageLevel.III);
        triage = triageRepository.save(triage);

        visit = new EmergencyVisit();
        visit.setVisitNo("VISIT-ROLLBACK");
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel("III");
        visit.setStatus(EmergencyVisitStatus.IN_TREATMENT);
        visit = visitRepository.save(visit);

        bed = new EmergencyBed();
        bed.setBedNo("OBS-77-01");
        bed.setSceneBedId("b77-01");
        bed.setSceneRoomId("f1-r77");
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
    @DisplayName("入观完成后外层事务回滚：留观、就诊、床位、日志全部不残留")
    void outerRollbackLeavesNoTrace() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> template.execute(status -> {
            bedService.admitObservation("b77-01", visit.getId(), "诊断", null, OPERATOR_ID);
            throw new IllegalStateException("boom after admit");
        }));

        assertEquals(0, observationRepository.count(), "留观记录必须回滚");
        assertEquals(0, logRepository.count(), "状态日志必须回滚");
        assertEquals(EmergencyVisitStatus.IN_TREATMENT,
                visitRepository.findById(visit.getId()).get().getStatus());
        EmergencyBed reloaded = bedRepository.findById(bed.getId()).get();
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, reloaded.getOperationalStatus());
        assertNull(reloaded.getStatusChangedAt());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isEmpty());
    }

    @Test
    @DisplayName("提交成功后：留观、就诊、床位、日志同时可见")
    void commitPersistsAllArtifacts() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.execute(status -> {
            bedService.admitObservation("b77-01", visit.getId(), "诊断", null, OPERATOR_ID);
            return null;
        });

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count());
        assertEquals(EmergencyVisitStatus.OBSERVING,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE,
                bedRepository.findById(bed.getId()).get().getOperationalStatus());
    }
}
