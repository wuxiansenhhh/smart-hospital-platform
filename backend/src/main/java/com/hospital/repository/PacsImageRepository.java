package com.hospital.repository;

import com.hospital.domain.PacsImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PacsImageRepository extends JpaRepository<PacsImage, Long> {

    List<PacsImage> findByRequestIdOrderByInstanceNoAsc(Long requestId);

    List<PacsImage> findByPatientId(Long patientId);

    long countByRequestId(Long requestId);
}
