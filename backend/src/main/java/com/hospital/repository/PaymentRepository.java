package com.hospital.repository;

import com.hospital.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByVisitId(Long visitId);

    List<Payment> findByPaidAtBetween(LocalDateTime start, LocalDateTime end);
}
