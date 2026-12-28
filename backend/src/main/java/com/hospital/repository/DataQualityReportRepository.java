package com.hospital.repository;

import com.hospital.domain.DataQualityReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataQualityReportRepository extends JpaRepository<DataQualityReport, Long> {
    List<DataQualityReport> findTop20ByOrderByCreatedAtDesc();
}
