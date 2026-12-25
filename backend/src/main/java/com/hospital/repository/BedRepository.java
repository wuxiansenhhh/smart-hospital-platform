package com.hospital.repository;

import com.hospital.domain.Bed;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface BedRepository extends JpaRepository<Bed, Long> {

    List<Bed> findAllByOrderByBedNoAsc();

    List<Bed> findByDeptIdOrderByBedNoAsc(Long deptId);

    List<Bed> findByStatusOrderByBedNoAsc(com.hospital.domain.enums.BedStatus status);

    /**
     * 事务内锁定住院床位（SELECT ... FOR UPDATE）。
     *
     * <p>调用方必须已处于外层事务中；该方法不自开事务。
     * 锁顺序固定为 EmergencyVisit → EmergencyBed → Inpatient Bed，任何路径不得反向。</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Bed b where b.id = :id")
    Optional<Bed> lockBed(@Param("id") Long id);
}
