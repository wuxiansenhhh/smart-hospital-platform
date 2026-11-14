package com.hospital.repository;

import com.hospital.domain.SupplyRequisition;
import com.hospital.domain.enums.RequisitionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplyRequisitionRepository extends JpaRepository<SupplyRequisition, Long> {

    List<SupplyRequisition> findAllByOrderByCreatedAtDesc();

    List<SupplyRequisition> findByStatusOrderByCreatedAtDesc(RequisitionStatus status);
}
