package com.hospital.repository;

import com.hospital.domain.HospitalTask;
import com.hospital.domain.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HospitalTaskRepository extends JpaRepository<HospitalTask, Long> {

    List<HospitalTask> findAllByOrderByCreatedAtDesc();

    List<HospitalTask> findByStatusOrderByCreatedAtDesc(TaskStatus status);

    Optional<HospitalTask> findByTaskNo(String taskNo);
}
