package com.hospital.repository;

import com.hospital.domain.SurgeryApply;
import com.hospital.domain.enums.SurgeryStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SurgeryApplyRepository extends JpaRepository<SurgeryApply, Long> {

    List<SurgeryApply> findAllByOrderByApplyTimeDesc();

    List<SurgeryApply> findByStatusOrderByApplyTimeDesc(SurgeryStatus status);

    List<SurgeryApply> findByPatientIdOrderByApplyTimeDesc(Long patientId);
}
