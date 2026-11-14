package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/**
 * 医生。
 *
 * <p>Phase 1 采用外键字段（Long deptId）而非 JPA 关联，避免序列化与懒加载问题。</p>
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "doctor")
public class Doctor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(length = 32)
    private String title;

    /** 性别：1 男，2 女 */
    @Column
    private Integer gender;

    @Column(length = 512)
    private String intro;

    @Column(nullable = false)
    private Integer status = 1;
}
