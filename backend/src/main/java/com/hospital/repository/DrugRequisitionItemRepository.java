package com.hospital.repository;

import com.hospital.domain.DrugRequisitionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DrugRequisitionItemRepository extends JpaRepository<DrugRequisitionItem, Long> {

    List<DrugRequisitionItem> findByRequisitionId(Long requisitionId);
}
