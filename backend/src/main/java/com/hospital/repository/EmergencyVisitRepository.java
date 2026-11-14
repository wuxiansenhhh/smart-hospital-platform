package com.hospital.repository;

import com.hospital.domain.EmergencyVisit;
import com.hospital.domain.enums.EmergencyVisitStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmergencyVisitRepository extends JpaRepository<EmergencyVisit, Long> {

    List<EmergencyVisit> findAllByOrderByVisitTimeDesc();

    List<EmergencyVisit> findByStatusOrderByVisitTimeDesc(EmergencyVisitStatus status);

    List<EmergencyVisit> findByPatientIdOrderByVisitTimeDesc(Long patientId);
}
