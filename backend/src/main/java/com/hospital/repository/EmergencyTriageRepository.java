package com.hospital.repository;

import com.hospital.domain.EmergencyTriage;
import com.hospital.domain.enums.TriageLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmergencyTriageRepository extends JpaRepository<EmergencyTriage, Long> {

    Optional<EmergencyTriage> findByTriageNo(String triageNo);

    List<EmergencyTriage> findAllByOrderByTriageTimeDesc();

    List<EmergencyTriage> findByTriageLevelOrderByTriageTimeDesc(TriageLevel level);

    List<EmergencyTriage> findByPatientIdOrderByTriageTimeDesc(Long patientId);
}
