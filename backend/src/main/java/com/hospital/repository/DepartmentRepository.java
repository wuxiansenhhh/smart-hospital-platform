package com.hospital.repository;

import com.hospital.domain.Department;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

    List<Department> findByStatus(Integer status);

    boolean existsByCode(String code);
}
