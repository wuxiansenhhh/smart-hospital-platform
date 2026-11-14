package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Department;
import com.hospital.domain.OperatingRoom;
import com.hospital.domain.Patient;
import com.hospital.domain.Surgery;
import com.hospital.domain.SurgeryApply;
import com.hospital.domain.User;
import com.hospital.domain.enums.RoomStatus;
import com.hospital.domain.enums.SurgeryStatus;
import com.hospital.dto.PreOpAssessmentRequest;
import com.hospital.dto.SurgeryApplyRequest;
import com.hospital.dto.SurgeryRecordRequest;
import com.hospital.dto.SurgeryScheduleRequest;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.OperatingRoomRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.SurgeryApplyRepository;
import com.hospital.repository.SurgeryRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 手术管理服务：手术申请 → 排程 → 术前评估 → 术中记录 → 术后复苏/完成 → 取消。
 *
 * <p>状态流转：APPLIED → SCHEDULED → PRE_OP_READY → IN_PROGRESS → IN_PACU → COMPLETED（可 CANCELLED）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SurgeryService {

    private final SurgeryApplyRepository applyRepository;
    private final SurgeryRepository surgeryRepository;
    private final OperatingRoomRepository roomRepository;
    private final PatientRepository patientRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    // ---------- 手术申请 ----------

    /** 提交手术申请。doctorId 为申请医生（当前登录用户）。 */
    @Transactional
    public SurgeryApply apply(SurgeryApplyRequest req, Long doctorId) {
        Patient patient = patientRepository.findById(req.getPatientId())
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        Department dept = departmentRepository.findById(req.getDeptId())
                .orElseThrow(() -> new BusinessException(404, "科室不存在"));
        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生账号不存在"));

        SurgeryApply apply = new SurgeryApply();
        apply.setApplyNo(generateNo("APP"));
        apply.setPatientId(patient.getId());
        apply.setDeptId(dept.getId());
        apply.setDeptName(dept.getName());
        apply.setDoctorId(doctor.getId());
        apply.setDoctorName(doctor.getName());
        apply.setPreOpDiagnosis(req.getPreOpDiagnosis());
        apply.setProposedProcedure(req.getProposedProcedure());
        apply.setSurgerySite(req.getSurgerySite());
        apply.setPatientPosition(req.getPatientPosition());
        apply.setUrgency(req.getUrgency() == null ? 0 : req.getUrgency());
        apply.setExpectedDate(req.getExpectedDate() == null ? LocalDate.now().plusDays(1) : req.getExpectedDate());
        apply.setProposedAnesthesia(req.getProposedAnesthesia());
        apply.setNote(req.getNote());
        apply.setStatus(SurgeryStatus.APPLIED);
        return fillNames(applyRepository.save(apply));
    }

    /** 术前评估/麻醉访视（由麻醉医师填写），完成后申请状态变为 PRE_OP_READY。 */
    @Transactional
    public SurgeryApply preOpAssess(PreOpAssessmentRequest req) {
        SurgeryApply apply = applyRepository.findById(req.getApplyId())
                .orElseThrow(() -> new BusinessException(404, "手术申请不存在"));
        if (apply.getStatus() == SurgeryStatus.CANCELLED) {
            throw new BusinessException("申请已取消，不可评估");
        }
        apply.setAnesthesiologistId(req.getAnesthesiologistId());
        apply.setAnesthesiologistName(req.getAnesthesiologistName());
        apply.setAsaStatus(req.getAsaStatus());
        apply.setAssessmentTime(LocalDateTime.now());
        apply.setPastHistory(req.getPastHistory());
        apply.setAllergy(req.getAllergy());
        apply.setAirway(req.getAirway());
        apply.setLabSummary(req.getLabSummary());
        apply.setAnesthesiaPlan(req.getAnesthesiaPlan());
        apply.setStatus(SurgeryStatus.PRE_OP_READY);
        return fillNames(applyRepository.save(apply));
    }

    // ---------- 排程 ----------

    /** 手术排程：分配手术室与团队，生成手术记录，状态进入 SCHEDULED（或 PRE_OP_READY）。 */
    @Transactional
    public Surgery schedule(SurgeryScheduleRequest req) {
        SurgeryApply apply = applyRepository.findById(req.getApplyId())
                .orElseThrow(() -> new BusinessException(404, "手术申请不存在"));
        if (apply.getStatus() == SurgeryStatus.CANCELLED) {
            throw new BusinessException("申请已取消，不可排程");
        }
        OperatingRoom room = roomRepository.findById(req.getRoomId())
                .orElseThrow(() -> new BusinessException(404, "手术室不存在"));
        if (room.getStatus() == RoomStatus.IN_USE) {
            throw new BusinessException("手术室使用中，请选择其他手术室");
        }

        Surgery surgery = new Surgery();
        surgery.setSurgeryNo(generateNo("SUR"));
        surgery.setApplyId(apply.getId());
        surgery.setPatientId(apply.getPatientId());
        surgery.setDeptId(apply.getDeptId());
        surgery.setDeptName(apply.getDeptName());
        surgery.setSurgeonId(req.getSurgeonId());
        surgery.setSurgeonName(req.getSurgeonName());
        surgery.setAssistantId(req.getAssistantId());
        surgery.setAssistantName(req.getAssistantName());
        surgery.setAnesthesiologistId(req.getAnesthesiologistId());
        surgery.setAnesthesiologistName(req.getAnesthesiologistName());
        surgery.setScrubNurseId(req.getScrubNurseId());
        surgery.setScrubNurseName(req.getScrubNurseName());
        surgery.setCirculatingNurseId(req.getCirculatingNurseId());
        surgery.setCirculatingNurseName(req.getCirculatingNurseName());
        surgery.setRoomId(room.getId());
        surgery.setRoomNo(room.getRoomNo());
        surgery.setScheduledStart(req.getScheduledStart() == null ? LocalDateTime.now().plusHours(1) : req.getScheduledStart());
        surgery.setProcedureName(apply.getProposedProcedure());
        surgery.setAnesthesiaType(req.getAnesthesiaType());
        surgery.setAsaStatus(apply.getAsaStatus());
        surgery.setPreOpDiagnosis(apply.getPreOpDiagnosis());
        // 若已做术前评估则进入 PRE_OP_READY，否则 SCHEDULED
        surgery.setStatus(apply.getStatus() == SurgeryStatus.PRE_OP_READY
                ? SurgeryStatus.PRE_OP_READY : SurgeryStatus.SCHEDULED);
        Surgery saved = fillNames(surgeryRepository.save(surgery));

        apply.setStatus(surgery.getStatus());
        apply.setSurgeryId(saved.getId());
        applyRepository.save(apply);

        return saved;
    }

    // ---------- 术中 ----------

    /** 手术开始：患者入室，手术室进入使用中。 */
    @Transactional
    public Surgery start(Long surgeryId) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if (surgery.getStatus() != SurgeryStatus.SCHEDULED
                && surgery.getStatus() != SurgeryStatus.PRE_OP_READY) {
            throw new BusinessException("当前状态不可开始手术");
        }
        surgery.setActualStart(LocalDateTime.now());
        surgery.setStatus(SurgeryStatus.IN_PROGRESS);
        OperatingRoom room = roomRepository.findById(surgery.getRoomId())
                .orElseThrow(() -> new BusinessException(404, "手术室不存在"));
        room.setStatus(RoomStatus.IN_USE);
        room.setCurrentSurgeryId(surgery.getId());
        roomRepository.save(room);
        return fillNames(surgeryRepository.save(surgery));
    }

    /** 保存术中/术后记录。 */
    @Transactional
    public Surgery saveRecord(SurgeryRecordRequest req) {
        Surgery surgery = surgeryRepository.findById(req.getSurgeryId())
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if (surgery.getStatus() != SurgeryStatus.IN_PROGRESS
                && surgery.getStatus() != SurgeryStatus.IN_PACU
                && surgery.getStatus() != SurgeryStatus.COMPLETED) {
            throw new BusinessException("手术尚未开始，不可记录");
        }
        if (req.getProcedureName() != null) surgery.setProcedureName(req.getProcedureName());
        if (req.getPostOpDiagnosis() != null) surgery.setPostOpDiagnosis(req.getPostOpDiagnosis());
        if (req.getProcedureDetail() != null) surgery.setProcedureDetail(req.getProcedureDetail());
        if (req.getFindings() != null) surgery.setFindings(req.getFindings());
        if (req.getBloodLoss() != null) surgery.setBloodLoss(req.getBloodLoss());
        if (req.getBloodTransfusion() != null) surgery.setBloodTransfusion(req.getBloodTransfusion());
        if (req.getUrineOutput() != null) surgery.setUrineOutput(req.getUrineOutput());
        if (req.getSpecimen() != null) surgery.setSpecimen(req.getSpecimen());
        if (req.getWoundClass() != null) surgery.setWoundClass(req.getWoundClass());
        return fillNames(surgeryRepository.save(surgery));
    }

    /** 手术完成（进入术后复苏 PACU，手术室转入消毒）。 */
    @Transactional
    public Surgery complete(Long surgeryId) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if (surgery.getStatus() != SurgeryStatus.IN_PROGRESS) {
            throw new BusinessException("手术进行中才可完成");
        }
        surgery.setActualEnd(LocalDateTime.now());
        surgery.setStatus(SurgeryStatus.IN_PACU);
        roomRepository.findById(surgery.getRoomId()).ifPresent(room -> {
            room.setStatus(RoomStatus.CLEANING);
            room.setCurrentSurgeryId(null);
            roomRepository.save(room);
        });
        return fillNames(surgeryRepository.save(surgery));
    }

    /** 复苏完成，手术送回病房，状态完成。 */
    @Transactional
    public Surgery dischargePacu(Long surgeryId) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if (surgery.getStatus() != SurgeryStatus.IN_PACU) {
            throw new BusinessException("非复苏状态，不可送出 PACU");
        }
        surgery.setStatus(SurgeryStatus.COMPLETED);
        return fillNames(surgeryRepository.save(surgery));
    }

    // ---------- 取消 ----------

    /** 取消手术申请（及关联手术记录），释放手术室。 */
    @Transactional
    public SurgeryApply cancel(Long applyId, String reason) {
        SurgeryApply apply = applyRepository.findById(applyId)
                .orElseThrow(() -> new BusinessException(404, "手术申请不存在"));
        if (apply.getStatus() == SurgeryStatus.COMPLETED) {
            throw new BusinessException("手术已完成，不可取消");
        }
        apply.setStatus(SurgeryStatus.CANCELLED);
        applyRepository.save(apply);
        surgeryRepository.findByApplyId(applyId).ifPresent(s -> {
            s.setStatus(SurgeryStatus.CANCELLED);
            s.setCancelReason(reason);
            surgeryRepository.save(s);
            roomRepository.findById(s.getRoomId()).ifPresent(r -> {
                r.setStatus(RoomStatus.IDLE);
                r.setCurrentSurgeryId(null);
                roomRepository.save(r);
            });
        });
        return fillNames(apply);
    }

    // ---------- 查询 ----------

    @Transactional(readOnly = true)
    public List<SurgeryApply> listApplies() {
        return applyRepository.findAllByOrderByApplyTimeDesc().stream()
                .map(this::fillNames).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Surgery> listSurgeries() {
        return surgeryRepository.findAllByOrderByIdDesc().stream()
                .map(this::fillNames).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Surgery> listByStatus(SurgeryStatus status) {
        return surgeryRepository.findByStatusOrderByScheduledStartAsc(status).stream()
                .map(this::fillNames).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Surgery> listByPatient(Long patientId) {
        return surgeryRepository.findByPatientIdOrderByActualStartDesc(patientId).stream()
                .map(this::fillNames).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Surgery get(Long id) {
        return fillNames(surgeryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在")));
    }

    // ---------- 手术室 ----------

    @Transactional(readOnly = true)
    public List<OperatingRoom> listRooms() {
        return roomRepository.findAllByOrderByRoomNoAsc();
    }

    @Transactional
    public OperatingRoom updateRoomStatus(Long roomId, RoomStatus status) {
        OperatingRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessException(404, "手术室不存在"));
        room.setStatus(status);
        return roomRepository.save(room);
    }

    // ---------- 安全核查（三方签字） ----------

    /**
     * 三方安全核查签字。
     *
     * @param surgeryId 手术 ID
     * @param role      角色：SURGEON / ANESTHESIOLOGIST / NURSE
     * @param userId    当前签字人（护士/麻醉/主刀），取自己 userId
     */
    @Transactional
    public Surgery safetyCheck(Long surgeryId, String role, Long userId) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if (surgery.getStatus() == SurgeryStatus.CANCELLED
                || surgery.getStatus() == SurgeryStatus.COMPLETED) {
            throw new BusinessException("当前状态不可执行安全核查");
        }
        LocalDateTime now = LocalDateTime.now();
        if ("SURGEON".equalsIgnoreCase(role)) {
            surgery.setSurgeonChecked(true);
            surgery.setSurgeonCheckTime(now);
            surgery.setSurgeonCheckBy(userId);
        } else if ("ANESTHESIOLOGIST".equalsIgnoreCase(role)) {
            surgery.setAnesthesiologistChecked(true);
            surgery.setAnesthesiologistCheckTime(now);
            surgery.setAnesthesiologistCheckBy(userId);
        } else if ("NURSE".equalsIgnoreCase(role)) {
            surgery.setNurseChecked(true);
            surgery.setNurseCheckTime(now);
            surgery.setNurseCheckBy(userId);
        } else {
            throw new BusinessException("无效的签字角色：" + role);
        }
        // 三方全部签字完成
        if (Boolean.TRUE.equals(surgery.getSurgeonChecked())
                && Boolean.TRUE.equals(surgery.getAnesthesiologistChecked())
                && Boolean.TRUE.equals(surgery.getNurseChecked())) {
            surgery.setSafetyCheckDone(true);
            surgery.setSafetyCheckTime(now);
        }
        return fillNames(surgeryRepository.save(surgery));
    }

    /** 撤销某一方签字（允许重新核查）。 */
    @Transactional
    public Surgery undoSafetyCheck(Long surgeryId, String role) {
        Surgery surgery = surgeryRepository.findById(surgeryId)
                .orElseThrow(() -> new BusinessException(404, "手术记录不存在"));
        if ("SURGEON".equalsIgnoreCase(role)) {
            surgery.setSurgeonChecked(false);
            surgery.setSurgeonCheckTime(null);
            surgery.setSurgeonCheckBy(null);
        } else if ("ANESTHESIOLOGIST".equalsIgnoreCase(role)) {
            surgery.setAnesthesiologistChecked(false);
            surgery.setAnesthesiologistCheckTime(null);
            surgery.setAnesthesiologistCheckBy(null);
        } else if ("NURSE".equalsIgnoreCase(role)) {
            surgery.setNurseChecked(false);
            surgery.setNurseCheckTime(null);
            surgery.setNurseCheckBy(null);
        } else {
            throw new BusinessException("无效的签字角色：" + role);
        }
        surgery.setSafetyCheckDone(false);
        surgery.setSafetyCheckTime(null);
        return fillNames(surgeryRepository.save(surgery));
    }

    // ---------- 工具 ----------

    private Surgery fillNames(Surgery s) {
        if (s.getPatientId() != null) {
            patientRepository.findById(s.getPatientId()).ifPresent(p -> {
                s.setPatientName(p.getName());
                s.setGender(p.getGender());
                if (p.getBirthDate() != null) {
                    s.setAge(Period.between(p.getBirthDate(), LocalDate.now()).getYears());
                }
            });
        }
        return s;
    }

    private SurgeryApply fillNames(SurgeryApply a) {
        if (a.getPatientId() != null) {
            patientRepository.findById(a.getPatientId()).ifPresent(p -> {
                a.setPatientName(p.getName());
                a.setGender(p.getGender());
                if (p.getBirthDate() != null) {
                    a.setAge(Period.between(p.getBirthDate(), LocalDate.now()).getYears());
                }
            });
        }
        return a;
    }

    private String generateNo(String prefix) {
        return prefix + LocalDateTime.now().format(NO_FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
