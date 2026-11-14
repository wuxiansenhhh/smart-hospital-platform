package com.hospital.repository;

import com.hospital.domain.HospitalAlert;
import com.hospital.domain.enums.AlertStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HospitalAlertRepository extends JpaRepository<HospitalAlert, Long> {

    List<HospitalAlert> findByStatusOrderByCreatedAtDesc(AlertStatus status);

    List<HospitalAlert> findAllByOrderByCreatedAtDesc();

    Optional<HospitalAlert> findByAlertNo(String alertNo);
}
