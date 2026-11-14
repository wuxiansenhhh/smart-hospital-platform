package com.hospital.repository;

import com.hospital.domain.ChargeItem;
import com.hospital.domain.enums.ChargeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface ChargeItemRepository extends JpaRepository<ChargeItem, Long> {

    List<ChargeItem> findByVisitIdAndStatus(Long visitId, ChargeStatus status);

    List<ChargeItem> findByPatientIdAndStatusOrderByCreatedAtAsc(Long patientId, ChargeStatus status);

    List<ChargeItem> findByVisitIdOrderByCreatedAtAsc(Long visitId);

    List<ChargeItem> findByStatusAndPaidAtBetween(ChargeStatus status, LocalDateTime start, LocalDateTime end);

    /** 统计某日已缴费总额（日报用）。 */
    @Query("SELECT COALESCE(SUM(c.amount), 0) FROM ChargeItem c WHERE c.status = :status AND c.paidAt BETWEEN :start AND :end")
    BigDecimal sumAmountByStatusAndPaidAtBetween(@Param("status") ChargeStatus status,
                                                  @Param("start") LocalDateTime start,
                                                  @Param("end") LocalDateTime end);

    long countByStatus(ChargeStatus status);
}
