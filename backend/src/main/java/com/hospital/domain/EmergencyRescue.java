package com.hospital.domain;

import com.hospital.domain.enums.GreenChannel;
import com.hospital.domain.enums.RescueStatus;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import javax.persistence.Transient;
import java.time.LocalDateTime;

/**
 * 急诊抢救记录：关联就诊，抢救团队、时间节点、措施、转归。
 */
@Data
@NoArgsConstructor
@Entity
@Table(name = "emergency_rescue")
public class EmergencyRescue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rescue_no", unique = true, nullable = false, length = 32)
    private String rescueNo;

    @Column(name = "visit_id", nullable = false)
    private Long visitId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    /** 主抢救医生 */
    @Column(name = "lead_doctor")
    private String leadDoctor;

    /** 麻醉医生 */
    @Column(name = "anesthesiologist")
    private String anesthesiologist;

    /** 抢救护士（多人逗号分隔） */
    @Column(length = 255)
    private String nurses;

    @Column(name = "rescue_diagnosis", length = 1000)
    private String rescueDiagnosis;

    /** 抢救经过 */
    @Column(name = "rescue_process", length = 4000)
    private String rescueProcess;

    /** 抢救用药 */
    @Column(name = "medications", length = 2000)
    private String medications;

    @Column(name = "start_time", nullable = false, updatable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    /** 抢救时长（分钟） */
    private Integer duration;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RescueStatus status = RescueStatus.ONGOING;

    /** 转归 */
    @Column(length = 255)
    private String outcome;

    /** 绿色通道类型 */
    @Enumerated(EnumType.STRING)
    @Column(name = "green_channel", length = 24)
    private GreenChannel greenChannel = GreenChannel.NONE;

    /** 绿色通道激活时间 */
    @Column(name = "channel_activated")
    private LocalDateTime channelActivated;

    // ---- 胸痛中心时间节点 ----
    @Column(name = "ecg_time")
    private LocalDateTime ecgTime;
    @Column(name = "troponin_time")
    private LocalDateTime troponinTime;
    @Column(name = "thrombolysis_time")
    private LocalDateTime thrombolysisTime;
    @Column(name = "cath_lab_time")
    private LocalDateTime cathLabTime;

    // ---- 卒中中心时间节点 ----
    @Column(name = "ct_time")
    private LocalDateTime ctTime;
    @Column(name = "rtpa_time")
    private LocalDateTime rtpaTime;
    @Column(name = "thrombectomy_time")
    private LocalDateTime thrombectomyTime;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (startTime == null) {
            startTime = LocalDateTime.now();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ---- 响应用瞬时字段 ----
    @Transient
    private String patientName;

    /** D2B（Door-to-Balloon）分钟，进门→球囊扩张（胸痛中心） */
    @Transient
    public Integer getD2bMinutes() {
        if (cathLabTime == null || startTime == null) return null;
        return (int) java.time.Duration.between(startTime, cathLabTime).toMinutes();
    }

    /** DNT（Door-to-Needle）分钟，进门→溶栓（卒中中心） */
    @Transient
    public Integer getDntMinutes() {
        if (rtpaTime == null || startTime == null) return null;
        return (int) java.time.Duration.between(startTime, rtpaTime).toMinutes();
    }

    /** 绿色通道是否达标（D2B<=90min / DNT<=60min） */
    @Transient
    public Boolean getChannelOnTarget() {
        if (greenChannel == GreenChannel.CHEST_PAIN && getD2bMinutes() != null) {
            return getD2bMinutes() <= 90;
        }
        if (greenChannel == GreenChannel.STROKE && getDntMinutes() != null) {
            return getDntMinutes() <= 60;
        }
        return null;
    }
}
