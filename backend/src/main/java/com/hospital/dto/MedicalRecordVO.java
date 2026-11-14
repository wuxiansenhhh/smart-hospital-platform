package com.hospital.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 病历视图对象：实体字段 + 关联名称 + AI 质控明细。
 */
@Data
public class MedicalRecordVO {

    private Long id;
    private String recordNo;
    private Long visitId;
    private Long patientId;
    private String patientName;
    private Long doctorId;
    private String doctorName;
    private String deptName;

    private String chiefComplaint;
    private String presentIllness;
    private String pastHistory;
    private String physicalExam;
    private String diagnosis;
    private String plan;

    private Integer aiQcScore;
    private List<EmrQcVO.Issue> aiIssues;

    private LocalDateTime createdAt;
}
