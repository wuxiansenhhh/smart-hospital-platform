package com.hospital.repository;

import com.hospital.domain.Prescription;
import com.hospital.domain.enums.PrescriptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {

    List<Prescription> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<Prescription> findByStatusOrderByCreatedAtAsc(PrescriptionStatus status);

    List<Prescription> findByVisitId(Long visitId);

    List<Prescription> findByCreatedAtBetween(java.time.LocalDateTime start, java.time.LocalDateTime end);
}
