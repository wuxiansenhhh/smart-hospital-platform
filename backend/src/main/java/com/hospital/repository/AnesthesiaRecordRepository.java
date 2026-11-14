package com.hospital.repository;

import com.hospital.domain.AnesthesiaRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnesthesiaRecordRepository extends JpaRepository<AnesthesiaRecord, Long> {

    Optional<AnesthesiaRecord> findBySurgeryId(Long surgeryId);

    List<AnesthesiaRecord> findByPatientIdOrderByCreatedAtDesc(Long patientId);
}
