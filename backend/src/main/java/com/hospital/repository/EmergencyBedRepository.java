package com.hospital.repository;

import com.hospital.domain.EmergencyBed;
import com.hospital.domain.enums.EmergencyBedOperationalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

/**
 * 急诊床位资源仓储。
 *
 * <p>锁方法只锁 emergency_bed 自身，不承担留观记录或住院床位的锁定职责。</p>
 */
public interface EmergencyBedRepository extends JpaRepository<EmergencyBed, Long> {

    Optional<EmergencyBed> findBySceneBedId(String sceneBedId);

    Optional<EmergencyBed> findByBedNo(String bedNo);

    List<EmergencyBed> findByOperationalStatusOrderByBedNoAsc(EmergencyBedOperationalStatus operationalStatus);

    /** 事务内锁定急诊床位（SELECT ... FOR UPDATE） */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from EmergencyBed b where b.id = :id")
    Optional<EmergencyBed> lockBed(@Param("id") Long id);
}
