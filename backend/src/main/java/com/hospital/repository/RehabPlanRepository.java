package com.hospital.repository;

import com.hospital.domain.RehabPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RehabPlanRepository extends JpaRepository<RehabPlan, Long> {
    List<RehabPlan> findByPatientIdOrderByCreatedAtDesc(Long patientId);
    Optional<RehabPlan> findByAdmissionId(Long admissionId);
    List<RehabPlan> findByStatus(String status);
}
