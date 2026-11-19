package com.hospital.repository;

import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.enums.EmergencyVisitStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface EmergencyVisitRepository extends JpaRepository<EmergencyVisit, Long> {

    Optional<EmergencyVisit> findByVisitNo(String visitNo);

    List<EmergencyVisit> findAllByOrderByVisitTimeDesc();

    List<EmergencyVisit> findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus status);

    List<EmergencyVisit> findByPatientIdOrderByVisitTimeDesc(Long patientId);

    /** 事务内锁定急诊就诊（SELECT ... FOR UPDATE），入观与转住院的统一第一把锁 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from EmergencyVisit v where v.id = :id")
    Optional<EmergencyVisit> lockVisit(@Param("id") Long id);
}
