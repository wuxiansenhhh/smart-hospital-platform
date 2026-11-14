package com.hospital.repository;

import com.hospital.domain.Surgery;
import com.hospital.domain.enums.SurgeryStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SurgeryRepository extends JpaRepository<Surgery, Long> {

    Optional<Surgery> findBySurgeryNo(String surgeryNo);

    Optional<Surgery> findByApplyId(Long applyId);

    List<Surgery> findAllByOrderByIdDesc();

    List<Surgery> findByStatusOrderByScheduledStartAsc(SurgeryStatus status);

    List<Surgery> findByPatientIdOrderByActualStartDesc(Long patientId);
}
