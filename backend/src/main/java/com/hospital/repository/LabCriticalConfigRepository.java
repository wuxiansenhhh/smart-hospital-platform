package com.hospital.repository;

import com.hospital.domain.LabCriticalConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabCriticalConfigRepository extends JpaRepository<LabCriticalConfig, Long> {

    Optional<LabCriticalConfig> findByTestItemAndIsActiveTrue(String testItem);

    List<LabCriticalConfig> findByIsActiveTrue();
}
