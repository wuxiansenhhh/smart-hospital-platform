package com.hospital.repository;

import com.hospital.domain.LabResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface LabResultRepository extends JpaRepository<LabResult, Long> {

    List<LabResult> findByRequestIdOrderByIdAsc(Long requestId);

    List<LabResult> findBySpecimenId(Long specimenId);

    List<LabResult> findByIsCriticalTrueAndCriticalAlertSentFalse();

    List<LabResult> findByStatusOrderByIdAsc(String status);

    @Modifying
    @Query("update LabResult r set r.criticalAlertSent = true where r.id in :ids")
    void markCriticalAlertSent(List<Long> ids);
}
