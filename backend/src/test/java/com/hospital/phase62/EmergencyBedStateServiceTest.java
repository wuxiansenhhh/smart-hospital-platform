package com.hospital.phase62;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.EmergencyBedStatusLog;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.service.EmergencyBedStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第一批：床位状态变更与日志写入基础能力。
 *
 * <p>验证事件与 from/to 的一致性、OCCUPIED 不落库、操作人必填、日志字段映射。</p>
 */
@DataJpaTest
@Import(EmergencyBedStateService.class)
class EmergencyBedStateServiceTest {

    @Autowired
    private EmergencyBedStateService stateService;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private EmergencyBedStatusLogRepository logRepository;

    private EmergencyBed bed;
    private final Long operatorId = 9001L;

    @BeforeEach
    void setUp() {
        bed = new EmergencyBed();
        bed.setBedNo("OBS-99-01");
        bed.setSceneBedId("b99-01");
        bed.setSceneRoomId("f1-r99");
        bed = bedRepository.save(bed);
    }

    @Test
    @DisplayName("ASSIGNED：日志为 AVAILABLE→OCCUPIED，运营态仍为 AVAILABLE")
    void assignedKeepsOperationalAvailable() {
        EmergencyBedStatusLog log = stateService.recordTransition(bed,
                EmergencyBedEventType.ASSIGNED,
                EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OCCUPIED,
                501L, "入观", operatorId);

        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, bed.getOperationalStatus(),
                "OCCUPIED 不得写入 operational_status");
        assertNull(bed.getStatusReason(), "ASSIGNED 不得写入 status_reason");
        assertNotNull(bed.getStatusChangedAt());

        assertEquals(bed.getId(), log.getBedId());
        assertEquals("b99-01", log.getSceneBedId());
        assertEquals(EmergencyBedEventType.ASSIGNED, log.getEventType());
        assertEquals(EmergencyBedDisplayStatus.AVAILABLE, log.getFromStatus());
        assertEquals(EmergencyBedDisplayStatus.OCCUPIED, log.getToStatus());
        assertEquals(501L, log.getObservationId());
        assertEquals(operatorId, log.getOperatorId());
        assertNotNull(log.getChangedAt());
    }

    @Test
    @DisplayName("RELEASED：OCCUPIED→CLEANING，运营态落库为 CLEANING")
    void releasedMovesToCleaning() {
        EmergencyBedStatusLog log = stateService.recordTransition(bed,
                EmergencyBedEventType.RELEASED,
                EmergencyBedOperationalStatus.CLEANING,
                EmergencyBedDisplayStatus.OCCUPIED,
                EmergencyBedDisplayStatus.CLEANING,
                501L, "离观返回家中", operatorId);

        assertEquals(EmergencyBedOperationalStatus.CLEANING, bed.getOperationalStatus());
        assertEquals("离观返回家中", bed.getStatusReason());
        assertEquals(EmergencyBedDisplayStatus.OCCUPIED, log.getFromStatus());
        assertEquals(EmergencyBedDisplayStatus.CLEANING, log.getToStatus());
        assertEquals(501L, log.getObservationId());
    }

    @Test
    @DisplayName("CLEANING_COMPLETED：CLEANING→AVAILABLE，observationId 为空")
    void cleaningCompletedReturnsAvailable() {
        bed.setOperationalStatus(EmergencyBedOperationalStatus.CLEANING);
        bedRepository.save(bed);

        EmergencyBedStatusLog log = stateService.recordTransition(bed,
                EmergencyBedEventType.CLEANING_COMPLETED,
                EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.CLEANING,
                EmergencyBedDisplayStatus.AVAILABLE,
                null, null, operatorId);

        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, bed.getOperationalStatus());
        assertNull(bed.getStatusReason());
        assertNull(log.getObservationId());
    }

    @Test
    @DisplayName("OUT_OF_SERVICE：必须填写原因")
    void outOfServiceRequiresReason() {
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.OUT_OF_SERVICE,
                EmergencyBedOperationalStatus.OUT_OF_SERVICE,
                EmergencyBedDisplayStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OUT_OF_SERVICE,
                null, "   ", operatorId));

        EmergencyBedStatusLog log = stateService.recordTransition(bed,
                EmergencyBedEventType.OUT_OF_SERVICE,
                EmergencyBedOperationalStatus.OUT_OF_SERVICE,
                EmergencyBedDisplayStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OUT_OF_SERVICE,
                null, "床栏损坏待维修", operatorId);

        assertEquals(EmergencyBedOperationalStatus.OUT_OF_SERVICE, bed.getOperationalStatus());
        assertEquals("床栏损坏待维修", bed.getStatusReason());
        assertEquals(EmergencyBedEventType.OUT_OF_SERVICE, log.getEventType());
    }

    @Test
    @DisplayName("RESTORED：仅 OUT_OF_SERVICE→AVAILABLE")
    void restoredFromOutOfService() {
        bed.setOperationalStatus(EmergencyBedOperationalStatus.OUT_OF_SERVICE);
        bed.setStatusReason("维修");
        bedRepository.save(bed);

        stateService.recordTransition(bed,
                EmergencyBedEventType.RESTORED,
                EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OUT_OF_SERVICE,
                EmergencyBedDisplayStatus.AVAILABLE,
                null, null, operatorId);

        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, bed.getOperationalStatus());
        assertNull(bed.getStatusReason());
    }

    @Test
    @DisplayName("非法组合与缺失参数一律拒绝")
    void rejectsInvalidRequests() {
        // ASSIGNED 不得改变运营态
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.ASSIGNED, EmergencyBedOperationalStatus.CLEANING,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.OCCUPIED, 501L, null, operatorId));

        // RELEASED 的 from 必须是 OCCUPIED
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.RELEASED, EmergencyBedOperationalStatus.CLEANING,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.CLEANING, 501L, null, operatorId));

        // ASSIGNED 缺少 observationId
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.ASSIGNED, EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.OCCUPIED, null, null, operatorId));

        // 缺少操作人
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.ASSIGNED, EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.AVAILABLE, EmergencyBedDisplayStatus.OCCUPIED, 501L, null, null));

        // CLEANING_COMPLETED 不得关联 observationId
        bed.setOperationalStatus(EmergencyBedOperationalStatus.CLEANING);
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.CLEANING_COMPLETED, EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.CLEANING, EmergencyBedDisplayStatus.AVAILABLE, 501L, null, operatorId));

        // RESTORED 只允许 OUT_OF_SERVICE
        assertThrows(IllegalArgumentException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.RESTORED, EmergencyBedOperationalStatus.AVAILABLE,
                EmergencyBedDisplayStatus.OUT_OF_SERVICE, EmergencyBedDisplayStatus.AVAILABLE, null, null, operatorId));

        assertEquals(0, logRepository.count(), "非法请求不得写入任何日志");
    }

    @Test
    @DisplayName("运营态枚举不包含 OCCUPIED")
    void operationalStatusHasNoOccupied() {
        List<String> names = Arrays.stream(EmergencyBedOperationalStatus.values())
                .map(Enum::name).collect(java.util.stream.Collectors.toList());
        assertEquals(3, names.size());
        assertTrue(names.contains("AVAILABLE"));
        assertTrue(names.contains("CLEANING"));
        assertTrue(names.contains("OUT_OF_SERVICE"));
        assertFalse(names.contains("OCCUPIED"));
    }
}
