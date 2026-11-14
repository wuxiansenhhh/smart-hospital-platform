package com.hospital.domain;

import com.hospital.domain.enums.InteractionSeverity;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/**
 * 药物相互作用规则：基于药品 ID 配对，用于处方审核。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "drug_interaction")
public class DrugInteraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "drug_a_id", nullable = false)
    private Long drugAId;

    @Column(name = "drug_a_name", length = 100)
    private String drugAName;

    @Column(name = "drug_b_id", nullable = false)
    private Long drugBId;

    @Column(name = "drug_b_name", length = 100)
    private String drugBName;

    /** 严重程度 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private InteractionSeverity severity = InteractionSeverity.MEDIUM;

    /** 相互作用机制 */
    @Column(length = 500)
    private String mechanism;

    /** 临床建议 */
    @Column(length = 500)
    private String recommendation;
}
