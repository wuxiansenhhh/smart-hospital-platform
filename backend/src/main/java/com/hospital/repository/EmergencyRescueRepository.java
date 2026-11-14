package com.hospital.repository;

import com.hospital.domain.EmergencyRescue;
import com.hospital.domain.enums.RescueStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmergencyRescueRepository extends JpaRepository<EmergencyRescue, Long> {

    List<EmergencyRescue> findByStatusOrderByStartTimeDesc(RescueStatus status);

    List<EmergencyRescue> findByVisitIdOrderByStartTimeDesc(Long visitId);

    List<EmergencyRescue> findByPatientIdOrderByStartTimeDesc(Long patientId);
}
