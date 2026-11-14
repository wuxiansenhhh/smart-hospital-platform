package com.hospital.repository;

import com.hospital.domain.Bed;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BedRepository extends JpaRepository<Bed, Long> {

    List<Bed> findAllByOrderByBedNoAsc();

    List<Bed> findByDeptIdOrderByBedNoAsc(Long deptId);

    List<Bed> findByStatusOrderByBedNoAsc(com.hospital.domain.enums.BedStatus status);
}
