package com.hospital.repository;

import com.hospital.domain.PatientVital;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface PatientVitalRepository extends JpaRepository<PatientVital, Long> {

    List<PatientVital> findByPatientIdOrderByRecordedAtDesc(Long patientId);

    List<PatientVital> findByPatientIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            Long patientId, LocalDateTime start, LocalDateTime end);

    PatientVital findFirstByPatientIdOrderByRecordedAtDesc(Long patientId);
}
