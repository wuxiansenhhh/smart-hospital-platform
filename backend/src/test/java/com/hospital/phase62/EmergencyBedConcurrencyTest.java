package com.hospital.phase62;

import com.hospital.common.BusinessException;
import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.Patient;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第二批 E1 / E2 并发测试。
 *
 * <p>两个请求使用独立线程与独立事务、CountDownLatch 同步起跑。
 * 结果只能验证应用锁、唯一约束与最终状态；H2 上的结果不等同于 PostgreSQL 行锁验证。</p>
 */
@DataJpaTest
@Import({EmergencyBedService.class, EmergencyBedStateService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedConcurrencyTest {

    private static final Long OPERATOR_ID = 7006L;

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
    @DisplayName("E1 同一就诊并发申请两张床：至多一条有效留观，一条 ASSIGNED")
    void sameVisitTwoBeds() throws Exception {
        Patient patient = createPatient("E1患者", "110101199007070007");
        EmergencyVisit visit = createVisit(patient, "VISIT-E1", EmergencyVisitStatus.IN_TREATMENT);
        createBed("OBS-44-01", "b44-01");
        createBed("OBS-44-02", "b44-02");

        List<Outcome> outcomes = runConcurrently(
                () -> bedService.admitObservation("b44-01", visit.getId(), "诊断", null, OPERATOR_ID),
                () -> bedService.admitObservation("b44-02", visit.getId(), "诊断", null, OPERATOR_ID));

        assertEquals(1, successes(outcomes), "同一就诊只允许一条有效留观");
        assertTrue(failures(outcomes).get(0).exception instanceof BusinessException,
                "失败请求必须是业务冲突: " + failures(outcomes).get(0).exception);

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count(), "ASSIGNED 日志最多一条");
        assertEquals(EmergencyVisitStatus.OBSERVING,
                visitRepository.findById(visit.getId()).get().getStatus());
        assertTrue(observationRepository.findActiveByVisitId(visit.getId()).isPresent());
    }

    @Test
    @DisplayName("E2 不同就诊并发申请同一张床：仅一个成功，一条 ASSIGNED")
    void twoVisitsOneBed() throws Exception {
        Patient p1 = createPatient("E2患者甲", "110101199008080008");
        Patient p2 = createPatient("E2患者乙", "110101199009090009");
        EmergencyVisit v1 = createVisit(p1, "VISIT-E2A", EmergencyVisitStatus.IN_TREATMENT);
        EmergencyVisit v2 = createVisit(p2, "VISIT-E2B", EmergencyVisitStatus.IN_TREATMENT);
        createBed("OBS-44-03", "b44-03");

        List<Outcome> outcomes = runConcurrently(
                () -> bedService.admitObservation("b44-03", v1.getId(), "诊断", null, OPERATOR_ID),
                () -> bedService.admitObservation("b44-03", v2.getId(), "诊断", null, OPERATOR_ID));

        assertEquals(1, successes(outcomes), "同一床位只允许一个有效占用");
        assertTrue(failures(outcomes).get(0).exception instanceof BusinessException,
                "失败请求必须是业务冲突: " + failures(outcomes).get(0).exception);

        assertEquals(1, observationRepository.count());
        assertEquals(1, logRepository.count(), "ASSIGNED 恰好一条");
        assertTrue(observationRepository.findActiveByBedId(
                bedRepository.findBySceneBedId("b44-03").get().getId()).isPresent());
    }

    // ---------- helpers ----------

    private List<Outcome> runConcurrently(Callable<?> first, Callable<?> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Outcome> outcomes = new ArrayList<>();

        try {
            List<Future<Outcome>> futures = new ArrayList<>();
            futures.add(pool.submit(guarded(first, ready, start)));
            futures.add(pool.submit(guarded(second, ready, start)));

            assertTrue(ready.await(10, TimeUnit.SECONDS), "两个线程必须都到达起跑屏障");
            start.countDown();

            for (Future<Outcome> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        return outcomes;
    }

    private Callable<Outcome> guarded(Callable<?> action, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            start.await(10, TimeUnit.SECONDS);
            try {
                action.call();
                return new Outcome(true, null);
            } catch (Exception e) {
                return new Outcome(false, e);
            }
        };
    }

    private long successes(List<Outcome> outcomes) {
        return outcomes.stream().filter(o -> o.success).count();
    }

    private List<Outcome> failures(List<Outcome> outcomes) {
        List<Outcome> failed = new ArrayList<>();
        for (Outcome o : outcomes) {
            if (!o.success) {
                failed.add(o);
            }
        }
        return failed;
    }

    private static class Outcome {
        final boolean success;
        final Exception exception;

        Outcome(boolean success, Exception exception) {
            this.success = success;
            this.exception = exception;
        }
    }

    private Patient createPatient(String name, String idCard) {
        Patient p = new Patient();
        p.setName(name);
        p.setIdCard(idCard);
        p.setGender(1);
        return patientRepository.save(p);
    }

    private EmergencyVisit createVisit(Patient patient, String visitNo, EmergencyVisitStatus status) {
        EmergencyTriage triage = new EmergencyTriage();
        triage.setTriageNo("TRG-" + visitNo);
        triage.setPatientId(patient.getId());
        triage.setNurseId(1L);
        triage.setChiefComplaint("并发测试");
        triage.setTriageLevel(TriageLevel.III);
        triageRepository.save(triage);

        EmergencyVisit visit = new EmergencyVisit();
        visit.setVisitNo(visitNo);
        visit.setTriageId(triage.getId());
        visit.setPatientId(patient.getId());
        visit.setTriageLevel("III");
        visit.setStatus(status);
        return visitRepository.save(visit);
    }

    private EmergencyBed createBed(String bedNo, String sceneBedId) {
        EmergencyBed bed = new EmergencyBed();
        bed.setBedNo(bedNo);
        bed.setSceneBedId(sceneBedId);
        bed.setSceneRoomId("f1-r44");
        return bedRepository.save(bed);
    }
}
