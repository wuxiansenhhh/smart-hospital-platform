package com.hospital.repository;

import com.hospital.domain.FollowupTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface FollowupTaskRepository extends JpaRepository<FollowupTask, Long> {
    List<FollowupTask> findByPatientIdOrderByScheduledTimeAsc(Long patientId);
    List<FollowupTask> findByStatusAndScheduledTimeBefore(String status, LocalDateTime time);
    List<FollowupTask> findByRehabPlanIdOrderByScheduledTimeAsc(Long rehabPlanId);
    long countByIsAbnormalTrue();
}
