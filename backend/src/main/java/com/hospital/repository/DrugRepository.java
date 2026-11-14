package com.hospital.repository;

import com.hospital.domain.Drug;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DrugRepository extends JpaRepository<Drug, Long> {

    List<Drug> findByNameContainingAndStatus(String name, Integer status);

    List<Drug> findByStatus(Integer status);

    Optional<Drug> findByCode(String code);
}
