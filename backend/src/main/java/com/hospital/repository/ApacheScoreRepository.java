package com.hospital.repository;

import com.hospital.domain.ApacheScore;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApacheScoreRepository extends JpaRepository<ApacheScore, Long> {

    List<ApacheScore> findByPatientIdOrderByScoredAtDesc(Long patientId);

    ApacheScore findFirstByPatientIdOrderByScoredAtDesc(Long patientId);
}
