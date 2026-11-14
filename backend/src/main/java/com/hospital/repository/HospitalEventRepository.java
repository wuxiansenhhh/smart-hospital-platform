package com.hospital.repository;

import com.hospital.domain.HospitalEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface HospitalEventRepository extends JpaRepository<HospitalEvent, Long> {

    List<HospitalEvent> findAllByOrderByTimestampDesc();

    List<HospitalEvent> findByTimestampAfterOrderByTimestampDesc(LocalDateTime after);

    List<HospitalEvent> findByPatientIdOrderByTimestampDesc(Long patientId);

    Optional<HospitalEvent> findByEventNo(String eventNo);
}
