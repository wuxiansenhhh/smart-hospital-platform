package com.hospital.repository;

import com.hospital.domain.Supply;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplyRepository extends JpaRepository<Supply, Long> {

    List<Supply> findByStatusOrderByIdAsc(Integer status);

    List<Supply> findByNameContainingOrCodeContaining(String name, String code);
}
