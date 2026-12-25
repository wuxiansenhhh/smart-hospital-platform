package com.hospital.phase62;

import com.hospital.domain.Bed;
import com.hospital.repository.BedRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.persistence.TransactionRequiredException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2D 第一批：住院床位悲观锁查询。
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BedRepositoryLockTest {

    @Autowired
    private BedRepository bedRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void tearDown() {
        bedRepository.deleteAll();
    }

    private Bed createBed(String bedNo) {
        Bed bed = new Bed();
        bed.setBedNo(bedNo);
        bed.setWardName("内科一病区");
        bed.setDeptId(2L);
        bed.setDeptName("内科");
        return bedRepository.save(bed);
    }

    @Test
    @DisplayName("事务内 lockBed 命中实际记录（SELECT ... FOR UPDATE）")
    void lockBedReturnsLockedEntity() {
        Bed saved = createBed("LOCK-001");
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        Bed locked = template.execute(status ->
                bedRepository.lockBed(saved.getId()).orElse(null));

        assertEquals(saved.getId(), locked.getId());
        assertEquals("LOCK-001", locked.getBedNo());
    }

    @Test
    @DisplayName("lockBed 对不存在的床位返回空")
    void lockBedUnknownIdReturnsEmpty() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);

        Optional<Bed> locked = template.execute(status -> bedRepository.lockBed(-1L));

        assertFalse(locked.isPresent());
    }

    @Test
    @DisplayName("无外层事务时调用悲观锁：直接失败，不会静默降级为普通查询")
    void lockQueryWithoutOuterTransactionFails() {
        Bed saved = createBed("LOCK-002");

        // Hibernate 对 PESSIMISTIC_WRITE 查询强制要求事务；
        // 业务代码必须在最外层 Service 事务内调用，才能让锁覆盖整个业务操作。
        InvalidDataAccessApiUsageException ex = assertThrows(InvalidDataAccessApiUsageException.class,
                () -> bedRepository.lockBed(saved.getId()));
        assertTrue(ex.getCause() instanceof TransactionRequiredException);
    }
}
