package com.hospital.repository;

import com.hospital.domain.DrugStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DrugStockRepository extends JpaRepository<DrugStock, Long> {

    Optional<DrugStock> findByStockNo(String stockNo);

    List<DrugStock> findByDrugIdOrderByExpiryDateAsc(Long drugId);

    List<DrugStock> findAllByOrderByDrugNameAsc();
}
