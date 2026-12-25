package com.hospital.phase62;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.enums.EmergencyBedDisplayStatus;
import com.hospital.domain.enums.EmergencyBedEventType;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.service.EmergencyBedStateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 6.2D 第一批：床位状态变更的事务语义。
 *
 * <p>关闭测试事务（NOT_SUPPORTED），使 Service 的 MANDATORY 语义与回滚行为可被真实验证。</p>
 */
@DataJpaTest
@Import(EmergencyBedStateService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedStateServiceTransactionTest {

    @Autowired
    private EmergencyBedStateService stateService;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private EmergencyBedStatusLogRepository logRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private EmergencyBed bed;

    @BeforeEach
    void setUp() {
        bed = new EmergencyBed();
        bed.setBedNo("OBS-99-02");
        bed.setSceneBedId("b99-02");
        bed.setSceneRoomId("f1-r99");
        bed = bedRepository.save(bed);
    }

    @AfterEach
    void tearDown() {
        logRepository.deleteAll();
        bedRepository.deleteAll();
    }

    @Test
    @DisplayName("无外层事务调用状态变更：直接拒绝，且不写任何数据")
    void requiresOuterTransaction() {
        assertThrows(TransactionException.class, () -> stateService.recordTransition(bed,
                EmergencyBedEventType.RELEASED,
                EmergencyBedOperationalStatus.CLEANING,
                EmergencyBedDisplayStatus.OCCUPIED,
                EmergencyBedDisplayStatus.CLEANING,
                501L, "离观", 9001L));

        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, bedRepository.findById(bed.getId()).get().getOperationalStatus());
        assertEquals(0, logRepository.count());
    }

    @Test
    @DisplayName("事务内成功提交：床位状态与日志同时落库")
    void committedTransitionPersistsBoth() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        template.execute(status -> {
            stateService.recordTransition(bed,
                    EmergencyBedEventType.RELEASED,
                    EmergencyBedOperationalStatus.CLEANING,
                    EmergencyBedDisplayStatus.OCCUPIED,
                    EmergencyBedDisplayStatus.CLEANING,
                    501L, "离观返回家中", 9001L);
            return null;
        });

        EmergencyBed reloaded = bedRepository.findById(bed.getId()).orElseThrow(AssertionError::new);
        assertEquals(EmergencyBedOperationalStatus.CLEANING, reloaded.getOperationalStatus());
        assertEquals("离观返回家中", reloaded.getStatusReason());
        assertNotNull(reloaded.getStatusChangedAt());
        assertEquals(1, logRepository.count());
    }

    @Test
    @DisplayName("事务回滚：床位状态与日志一起回滚")
    void rolledBackTransitionLeavesNoTrace() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> template.execute(status -> {
            stateService.recordTransition(bed,
                    EmergencyBedEventType.RELEASED,
                    EmergencyBedOperationalStatus.CLEANING,
                    EmergencyBedDisplayStatus.OCCUPIED,
                    EmergencyBedDisplayStatus.CLEANING,
                    501L, "离观返回家中", 9001L);
            throw new IllegalStateException("boom");
        }));

        EmergencyBed reloaded = bedRepository.findById(bed.getId()).orElseThrow(AssertionError::new);
        assertEquals(EmergencyBedOperationalStatus.AVAILABLE, reloaded.getOperationalStatus());
        assertNull(reloaded.getStatusReason());
        assertEquals(0, logRepository.count(), "回滚后不得残留状态日志");
    }
}
