package com.hospital.repository;

import com.hospital.domain.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DoctorRepository extends JpaRepository<Doctor, Long> {

    List<Doctor> findByDeptIdAndStatus(Long deptId, Integer status);

    List<Doctor> findByStatus(Integer status);
}
