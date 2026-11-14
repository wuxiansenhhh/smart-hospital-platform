package com.hospital.domain;

import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * PACS 影像文件记录（简化版，存伪 base64 供前端演示预览）。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "pacs_image")
public class PacsImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    /** 序列号 / Instance Number */
    @Column(name = "instance_no", nullable = false)
    private Integer instanceNo;

    /** SOP Instance UID */
    @Column(name = "sop_uid", length = 64)
    private String sopUid;

    /** 文件大小（字节） */
    @Column
    private Long fileSize;

    /** 宽度像素 */
    @Column
    private Integer width;

    /** 高度像素 */
    @Column
    private Integer height;

    /** 窗宽 */
    @Column(name = "window_center")
    private Integer windowCenter;

    /** 窗位 */
    @Column(name = "window_width")
    private Integer windowWidth;

    /** 缩略图 base64（用于列表快速预览） */
    @Lob
    @Column(name = "thumb_base64", columnDefinition = "TEXT")
    private String thumbBase64;

    /** 完整影像 base64（伪 DICOM PNG） */
    @Lob
    @Column(name = "image_base64", columnDefinition = "TEXT")
    private String imageBase64;

    @Column(name = "upload_time")
    private LocalDateTime uploadTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (uploadTime == null) {
            uploadTime = LocalDateTime.now();
        }
    }
}
