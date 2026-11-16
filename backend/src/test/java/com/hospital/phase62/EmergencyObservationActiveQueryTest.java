package com.hospital.phase62;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.enums.ObservationStatus;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyObservationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2B：在观查询语义。
 *
 * <p>验证 findActiveByBedId / findActiveByVisitId 只命中 active 字段非空的记录，
 * 已结束（active 已清空）的历史记录不会被当作在观记录。</p>
 */
@DataJpaTest
class EmergencyObservationActiveQueryTest {

    @Autowired
    private EmergencyObservationRepository repository;

    @Autowired
    private EmergencyBedRepository bedRepository;

    @Test
    @DisplayName("按有效床位/就诊查询：不返回已结束记录")
    void activeQueryIgnoresClosedRecords() {
        Long firstBedId = bed("OBS-Q1-01", "bq1-01", "f1-rq1");
        Long secondBedId = bed("OBS-Q1-02", "bq1-02", "f1-rq2");
        EmergencyObservation active = observation("Q1", firstBedId, 21L);
        EmergencyObservation closed = observation("Q2", secondBedId, 22L);
        closed.setStatus(ObservationStatus.DISCHARGED);
        closed.setDischargeTime(LocalDateTime.now());
        closed.markClosed();
        repository.saveAll(java.util.Arrays.asList(active, closed));

        assertTrue(repository.findActiveByBedId(firstBedId).isPresent(), "有效床位应能查到");
        assertEquals(active.getId(), repository.findActiveByBedId(firstBedId).get().getId());
        assertFalse(repository.findActiveByBedId(secondBedId).isPresent(), "已结束记录的床位不得被当作在观");

        assertTrue(repository.findActiveByVisitId(21L).isPresent(), "有效就诊应能查到");
        assertEquals(active.getId(), repository.findActiveByVisitId(21L).get().getId());
        assertFalse(repository.findActiveByVisitId(22L).isPresent(), "已结束记录的就诊不得被当作在观");
    }

    @Test
    @DisplayName("按 bedId 查历史：同时包含在观与已结束记录")
    void historyQueryIncludesClosedRecords() {
        Long bedId = bed("OBS-Q3-01", "bq3-01", "f1-rq3");
        EmergencyObservation active = observation("Q3", bedId, 23L);
        EmergencyObservation closed = observation("Q4", bedId, 24L);
        closed.setStatus(ObservationStatus.DISCHARGED);
        closed.setDischargeTime(LocalDateTime.now());
        closed.markClosed();
        repository.saveAll(java.util.Arrays.asList(active, closed));

        List<EmergencyObservation> history = repository.findByBedIdOrderByAdmitTimeDesc(bedId);
        assertEquals(2, history.size(), "按 bedId 的历史查询应包含已结束记录");
    }

    private Long bed(String bedNo, String sceneBedId, String sceneRoomId) {
        EmergencyBed bed = new EmergencyBed();
        bed.setBedNo(bedNo);
        bed.setSceneBedId(sceneBedId);
        bed.setSceneRoomId(sceneRoomId);
        bed.setDemoData(false);
        return bedRepository.save(bed).getId();
    }

    private EmergencyObservation observation(String obsNo, Long bedId, Long visitId) {
        EmergencyObservation observation = new EmergencyObservation();
        observation.setObsNo(obsNo);
        observation.setVisitId(visitId);
        observation.setPatientId(1L);
        observation.setBedId(bedId);
        observation.setStatus(ObservationStatus.OBSERVING);
        observation.setAdmitTime(LocalDateTime.now());
        observation.setDemoData(false);
        observation.markActive();
        return observation;
    }
}
