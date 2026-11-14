package com.hospital.repository;

import com.hospital.domain.LabSpecimen;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabSpecimenRepository extends JpaRepository<LabSpecimen, Long> {

    List<LabSpecimen> findByRequestId(Long requestId);

    List<LabSpecimen> findByPatientId(Long patientId);

    List<LabSpecimen> findByStatusOrderByCreatedAtAsc(String status);

    Optional<LabSpecimen> findBySpecimenCode(String specimenCode);
}
