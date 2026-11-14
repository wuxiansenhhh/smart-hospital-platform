package com.hospital.repository;

import com.hospital.domain.DrugRequisition;
import com.hospital.domain.enums.RequisitionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DrugRequisitionRepository extends JpaRepository<DrugRequisition, Long> {

    List<DrugRequisition> findAllByOrderByApplyTimeDesc();

    List<DrugRequisition> findByStatusOrderByApplyTimeDesc(RequisitionStatus status);

    List<DrugRequisition> findByRequestDeptIdOrderByApplyTimeDesc(Long deptId);
}
