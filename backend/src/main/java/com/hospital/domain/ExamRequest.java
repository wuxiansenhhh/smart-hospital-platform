package com.hospital.domain;

import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 检查/检验申请单（LIS/PACS/ECG 统一模型，Phase 3 简化版）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "exam_request")
public class ExamRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_no", unique = true, nullable = false, length = 32)
    private String examNo;

    @Column(name = "visit_id", nullable = false)
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_type", nullable = false, length = 10)
    private ExamType examType;

    /** 项目名称，如 血常规五分类 / 胸部CT平扫 / 十二导联心电图 */
    @Column(name = "item_name", nullable = false, length = 100)
    private String itemName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ExamStatus status = ExamStatus.ORDERED;

    /** 临床诊断/申请备注 */
    @Column(name = "clinical_note", length = 300)
    private String clinicalNote;

    /** 报告文本 */
    @Lob
    @Column(name = "report_text", columnDefinition = "TEXT")
    private String reportText;

    /** 报告结论 */
    @Column(name = "report_conclusion", length = 300)
    private String reportConclusion;

    @Column(name = "reporter_id")
    private Long reporterId;

    @Column(name = "reported_at")
    private LocalDateTime reportedAt;

    // ---- PACS 影像专用字段（仅 examType=PACS 时有值）----

    /** 检查类型: CT/MR/DR/US/DSA/ECT */
    @Column(length = 10)
    private String modality;

    /** 检查部位: CHEST/ABDOMEN/HEAD/SPINE/EXTREMITY 等 */
    @Column(name = "body_part", length = 50)
    private String bodyPart;

    /** 影像号 / Study Instance UID */
    @Column(name = "study_uid", length = 64)
    private String studyUid;

    /** 影像文件列表（JSON 数组，简化存储） */
    @Lob
    @Column(name = "image_list", columnDefinition = "TEXT")
    private String imageList;

    /** 结构化影像报告（JSON：{findings, impression, techNote}） */
    @Lob
    @Column(name = "structured_report", columnDefinition = "TEXT")
    private String structuredReport;

    /** 费用 */
    @Column(precision = 10, scale = 2)
    private BigDecimal fee;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    @Transient
    private String doctorName;
}
