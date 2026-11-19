package com.hospital.repository;

import com.hospital.domain.EmergencyBedStatusLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 急诊床位资源状态日志仓储：只读查询为主，写入由 Service 负责。
 */
public interface EmergencyBedStatusLogRepository extends JpaRepository<EmergencyBedStatusLog, Long> {

    List<EmergencyBedStatusLog> findByBedIdOrderByChangedAtAsc(Long bedId);

    List<EmergencyBedStatusLog> findTop5ByBedIdOrderByChangedAtDesc(Long bedId);

    List<EmergencyBedStatusLog> findByObservationIdOrderByChangedAtAsc(Long observationId);
}
