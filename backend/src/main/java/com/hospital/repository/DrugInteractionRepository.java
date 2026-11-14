package com.hospital.repository;

import com.hospital.domain.DrugInteraction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DrugInteractionRepository extends JpaRepository<DrugInteraction, Long> {

    /** 查询某药品参与的所有相互作用（A 端或 B 端）。 */
    @Query("SELECT d FROM DrugInteraction d WHERE d.drugAId = :id OR d.drugBId = :id")
    List<DrugInteraction> findByDrugId(@Param("id") Long drugId);
}
