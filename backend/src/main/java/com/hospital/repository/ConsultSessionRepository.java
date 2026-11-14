package com.hospital.repository;

import com.hospital.domain.ConsultSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConsultSessionRepository extends JpaRepository<ConsultSession, Long> {
    List<ConsultSession> findByDoctorIdAndStatusOrderByCreatedAtDesc(Long doctorId, String status);
    List<ConsultSession> findByPatientIdOrderByCreatedAtDesc(Long patientId);
    List<ConsultSession> findAllByOrderByCreatedAtDesc();
}
