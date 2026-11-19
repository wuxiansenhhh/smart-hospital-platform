package com.hospital.repository;

import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.enums.ObservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmergencyObservationRepository extends JpaRepository<EmergencyObservation, Long> {

    Optional<EmergencyObservation> findByObsNo(String obsNo);

    List<EmergencyObservation> findByStatusOrderByAdmitTimeDesc(ObservationStatus status);

    List<EmergencyObservation> findByVisitIdOrderByAdmitTimeDesc(Long visitId);

    List<EmergencyObservation> findByPatientIdOrderByAdmitTimeDesc(Long patientId);

    /** 按床位查当前有效在观记录（active_bed_id 唯一，最多一条） */
    @Query("select o from EmergencyObservation o where o.activeBedId = :bedId")
    Optional<EmergencyObservation> findActiveByBedId(@Param("bedId") Long bedId);

    /** 按就诊查当前有效在观记录（active_visit_id 唯一，最多一条） */
    @Query("select o from EmergencyObservation o where o.activeVisitId = :visitId")
    Optional<EmergencyObservation> findActiveByVisitId(@Param("visitId") Long visitId);

    List<EmergencyObservation> findByBedIdOrderByAdmitTimeDesc(Long bedId);
}
