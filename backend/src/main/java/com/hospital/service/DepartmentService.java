package com.hospital.service;

import com.hospital.domain.Department;
import com.hospital.repository.DepartmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;

    @Transactional(readOnly = true)
    public List<Department> listActive() {
        return departmentRepository.findByStatus(1);
    }

    @Transactional(readOnly = true)
    public Department get(Long id) {
        return departmentRepository.findById(id).orElse(null);
    }
}
