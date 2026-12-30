package com.hospital.repository;

import com.hospital.domain.DataQualityRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataQualityRuleRepository extends JpaRepository<DataQualityRule, Long> {
    List<DataQualityRule> findByEnabledTrue();
}
