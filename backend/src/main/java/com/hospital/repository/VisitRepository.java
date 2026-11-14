package com.hospital.repository;

import com.hospital.domain.Visit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VisitRepository extends JpaRepository<Visit, Long> {

    List<Visit> findByPatientIdOrderByStartedAtDesc(Long patientId);

    List<Visit> findByDoctorIdAndStatusOrderByStartedAtDesc(Long doctorId, String status);
}
