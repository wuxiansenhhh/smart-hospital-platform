package com.hospital.repository;

import com.hospital.domain.ExamRequest;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExamRequestRepository extends JpaRepository<ExamRequest, Long> {

    List<ExamRequest> findByStatusOrderByCreatedAtAsc(ExamStatus status);

    List<ExamRequest> findByStatusAndExamTypeOrderByCreatedAtAsc(ExamStatus status, ExamType examType);

    List<ExamRequest> findByExamTypeOrderByCreatedAtDesc(ExamType examType);

    List<ExamRequest> findByVisitId(Long visitId);

    List<ExamRequest> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<ExamRequest> findByCreatedAtBetween(java.time.LocalDateTime start, java.time.LocalDateTime end);
}
