package com.hospital.repository;

import com.hospital.domain.PrescriptionTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrescriptionTemplateRepository extends JpaRepository<PrescriptionTemplate, Long> {
    List<PrescriptionTemplate> findByCategoryOrderByUsageCountDesc(String category);
    List<PrescriptionTemplate> findByApplicableDiseaseContainingOrderByUsageCountDesc(String keyword);
    List<PrescriptionTemplate> findAll();
}
