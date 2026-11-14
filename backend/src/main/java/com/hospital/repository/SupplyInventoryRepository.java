package com.hospital.repository;

import com.hospital.domain.Supply;
import com.hospital.domain.SupplyInventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SupplyInventoryRepository extends JpaRepository<SupplyInventory, Long> {

    @Query("SELECT i FROM SupplyInventory i WHERE i.supplyId = :supplyId AND i.quantity > 0 ORDER BY i.expiryDate ASC, i.id ASC")
    List<SupplyInventory> findAvailableBySupplyId(@Param("supplyId") Long supplyId);

    Optional<SupplyInventory> findBySupplyIdAndBatchNo(Long supplyId, String batchNo);

    /** 某耗材总库存。 */
    @Query("SELECT COALESCE(SUM(i.quantity), 0) FROM SupplyInventory i WHERE i.supplyId = :supplyId")
    int totalStockBySupplyId(@Param("supplyId") Long supplyId);

    /** 低于最小库存的耗材列表。 */
    @Query("SELECT s FROM Supply s WHERE s.status = 1 AND s.minStock > 0 AND " +
            "(SELECT COALESCE(SUM(i.quantity), 0) FROM SupplyInventory i WHERE i.supplyId = s.id) < s.minStock")
    List<Supply> findLowStockSupplies();
}
