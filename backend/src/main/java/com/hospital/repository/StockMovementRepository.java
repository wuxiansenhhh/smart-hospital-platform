package com.hospital.repository;

import com.hospital.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    List<StockMovement> findAllByOrderByMovementTimeDesc();

    List<StockMovement> findByDrugIdOrderByMovementTimeDesc(Long drugId);

    List<StockMovement> findByRequisitionIdOrderByMovementTimeDesc(Long requisitionId);
}
