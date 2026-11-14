package com.hospital.repository;

import com.hospital.domain.EmrTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmrTemplateRepository extends JpaRepository<EmrTemplate, Long> {

    List<EmrTemplate> findByEnabledAndScope(Integer enabled, String scope);

    List<EmrTemplate> findByEnabledAndCategory(Integer enabled, String category);

    /**
     * 查询对某医生可见的模板：GLOBAL 全部 + 该医生所属 DEPT + DOCTOR 自己创建的。
     */
    @Query("SELECT t FROM EmrTemplate t WHERE t.enabled = 1 AND (" +
            "t.scope = 'GLOBAL' OR " +
            "(t.scope = 'DEPT' AND t.deptId = :deptId) OR " +
            "(t.scope = 'DOCTOR' AND t.doctorId = :doctorId)) " +
            "ORDER BY t.category, t.name")
    List<EmrTemplate> findVisibleToDoctor(@Param("deptId") Long deptId, @Param("doctorId") Long doctorId);
}
