package com.hospital.repository;

import com.hospital.domain.EmergencyObservation;
import com.hospital.domain.enums.ObservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmergencyObservationRepository extends JpaRepository<EmergencyObservation, Long> {

    List<EmergencyObservation> findByStatusOrderByAdmitTimeDesc(ObservationStatus status);

    List<EmergencyObservation> findByVisitIdOrderByAdmitTimeDesc(Long visitId);

    List<EmergencyObservation> findByPatientIdOrderByAdmitTimeDesc(Long patientId);
}
