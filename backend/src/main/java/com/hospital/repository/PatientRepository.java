package com.hospital.repository;

import com.hospital.domain.Patient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<Patient, Long> {

    /** 按身份证号查询患者（建档幂等）。 */
    Optional<Patient> findByIdCard(String idCard);

    /** 按姓名或身份证号模糊搜索（患者档案页）。 */
    List<Patient> findTop50ByNameContainingOrIdCardContainingOrderByIdDesc(String name, String idCard);
}
