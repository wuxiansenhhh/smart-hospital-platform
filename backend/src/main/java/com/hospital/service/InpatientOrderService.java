package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Doctor;
import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.InpatientOrder;
import com.hospital.domain.User;
import com.hospital.domain.enums.AdmissionStatus;
import com.hospital.domain.enums.OrderStatus;
import com.hospital.dto.OrderCreateRequest;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.InpatientOrderRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 住院医嘱服务：开立 / 停止 / 查询。
 */
@Service
@RequiredArgsConstructor
public class InpatientOrderService {

    private final InpatientOrderRepository orderRepository;
    private final InpatientAdmissionRepository admissionRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 开立医嘱（医生）。 */
    @Transactional
    public InpatientOrder create(OrderCreateRequest req, Long doctorId) {
        InpatientAdmission adm = admissionRepository.findById(req.getAdmissionId())
                .orElseThrow(() -> new BusinessException(404, "住院记录不存在"));
        if (adm.getStatus() == AdmissionStatus.DISCHARGED) {
            throw new BusinessException("患者已出院，不可开立医嘱");
        }
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));

        InpatientOrder order = new InpatientOrder();
        order.setOrderNo(generateOrderNo());
        order.setAdmissionId(req.getAdmissionId());
        order.setPatientId(req.getPatientId());
        order.setOrderType(req.getOrderType());
        order.setCategory(req.getCategory());
        order.setContent(req.getContent());
        order.setUsage(req.getUsage());
        order.setDosage(req.getDosage());
        order.setFrequency(req.getFrequency());
        order.setDays(req.getDays());
        order.setDoctorId(doctorId);
        order.setStatus(OrderStatus.ACTIVE);
        return fillNames(orderRepository.save(order), doctor, adm);
    }

    /** 停止医嘱（医生操作）。ACTIVE / CHECKED 状态均可停止。 */
    @Transactional
    public InpatientOrder stop(Long orderId, Long doctorId, String reason) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        OrderStatus s = order.getStatus();
        if (s != OrderStatus.ACTIVE && s != OrderStatus.CHECKED) {
            throw new BusinessException("医嘱状态为 " + s + "，不可停止");
        }
        order.setStatus(OrderStatus.STOPPED);
        order.setStopTime(LocalDateTime.now());
        order.setStoppedBy(doctorId);
        order.setStopReason(reason);
        return fillNames(orderRepository.save(order), null, null);
    }

    /** 作废医嘱（医生操作，带原因）。ACTIVE / CHECKED / DRAFT 均可。 */
    @Transactional
    public InpatientOrder cancel(Long orderId, Long doctorId, String reason) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        OrderStatus s = order.getStatus();
        if (s == OrderStatus.EXECUTED || s == OrderStatus.STOPPED || s == OrderStatus.CANCELLED) {
            throw new BusinessException("医嘱状态为 " + s + "，不可作废");
        }
        order.setStatus(OrderStatus.CANCELLED);
        order.setStopTime(LocalDateTime.now());
        order.setStoppedBy(doctorId);
        order.setCancelReason(reason);
        return fillNames(orderRepository.save(order), null, null);
    }

    @Transactional(readOnly = true)
    public List<InpatientOrder> listByAdmission(Long admissionId) {
        return orderRepository.findByAdmissionIdOrderByStartTimeDesc(admissionId)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<InpatientOrder> listByPatient(Long patientId) {
        return orderRepository.findByPatientIdOrderByStartTimeDesc(patientId)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 执行中的医嘱（护士站）。 */
    @Transactional(readOnly = true)
    public List<InpatientOrder> listActive() {
        return orderRepository.findByStatusOrderByStartTimeDesc(OrderStatus.ACTIVE)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 已校对待执行医嘱（护士站）。 */
    @Transactional(readOnly = true)
    public List<InpatientOrder> listChecked() {
        return orderRepository.findByStatusOrderByStartTimeDesc(OrderStatus.CHECKED)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 已执行医嘱（护士站）。 */
    @Transactional(readOnly = true)
    public List<InpatientOrder> listExecuted() {
        return orderRepository.findByStatusOrderByStartTimeDesc(OrderStatus.EXECUTED)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    /** 历史医嘱：已停止 / 已作废 / 草稿 */
    public List<InpatientOrder> listHistory() {
        List<OrderStatus> statuses = Arrays.asList(OrderStatus.STOPPED, OrderStatus.CANCELLED, OrderStatus.DRAFT);
        return orderRepository.findByStatusInOrderByStartTimeDesc(statuses)
                .stream()
                .map(this::fillNames)
                .collect(Collectors.toList());
    }

    // ---- 护士执行流程 ----

    /** 校对医嘱（护士）。状态 ACTIVE → CHECKED。 */
    @Transactional
    public InpatientOrder check(Long orderId, Long nurseId) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        if (order.getStatus() != OrderStatus.ACTIVE) {
            throw new BusinessException("医嘱状态为 " + order.getStatus() + "，不可校对（仅 ACTIVE 可校对）");
        }
        order.setStatus(OrderStatus.CHECKED);
        order.setCheckedBy(nurseId);
        order.setCheckedTime(LocalDateTime.now());
        return fillNames(orderRepository.save(order), null, null);
    }

    /** 执行医嘱（护士）。状态 CHECKED → EXECUTED。 */
    @Transactional
    public InpatientOrder execute(Long orderId, Long nurseId, Integer executedQuantity) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        if (order.getStatus() != OrderStatus.CHECKED) {
            throw new BusinessException("医嘱状态为 " + order.getStatus() + "，不可执行（仅 CHECKED 可执行）");
        }
        order.setStatus(OrderStatus.EXECUTED);
        order.setExecutedBy(nurseId);
        order.setExecutedTime(LocalDateTime.now());
        if (executedQuantity != null) {
            order.setExecutedQuantity(executedQuantity);
        }
        return fillNames(orderRepository.save(order), null, null);
    }

    /** 撤销校对（用于重新校对或取消操作）。 */
    @Transactional
    public InpatientOrder undoCheck(Long orderId) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        if (order.getStatus() != OrderStatus.CHECKED) {
            throw new BusinessException("医嘱状态为 " + order.getStatus() + "，不可撤销校对");
        }
        order.setStatus(OrderStatus.ACTIVE);
        order.setCheckedBy(null);
        order.setCheckedTime(null);
        return fillNames(orderRepository.save(order), null, null);
    }

    /** 撤销执行（仅短期医嘱允许，长期医嘱应停止后重新开立）。 */
    @Transactional
    public InpatientOrder undoExecute(Long orderId) {
        InpatientOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(404, "医嘱不存在"));
        if (order.getStatus() != OrderStatus.EXECUTED) {
            throw new BusinessException("医嘱状态为 " + order.getStatus() + "，不可撤销执行");
        }
        order.setStatus(OrderStatus.CHECKED);
        order.setExecutedBy(null);
        order.setExecutedTime(null);
        order.setExecutedQuantity(null);
        return fillNames(orderRepository.save(order), null, null);
    }

    private String generateOrderNo() {
        return "ORD" + LocalDateTime.now().format(NO_FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private InpatientOrder fillNames(InpatientOrder order, Doctor doctor, InpatientAdmission adm) {
        if (doctor == null && order.getDoctorId() != null) {
            doctor = doctorRepository.findById(order.getDoctorId()).orElse(null);
        }
        if (adm == null && order.getAdmissionId() != null) {
            adm = admissionRepository.findById(order.getAdmissionId()).orElse(null);
        }
        if (doctor != null) {
            order.setDoctorName(doctor.getName());
        }
        if (adm != null) {
            order.setDeptName(adm.getDeptName());
            order.setPatientName(adm.getPatientName());
            if (order.getPatientName() == null && adm.getPatientId() != null) {
                order.setPatientName(String.valueOf(adm.getPatientId()));
            }
        }
        if (order.getCheckedBy() != null) {
            User u = userRepository.findById(order.getCheckedBy()).orElse(null);
            if (u != null) {
                order.setCheckedByName(u.getName());
            }
        }
        if (order.getExecutedBy() != null) {
            User u = userRepository.findById(order.getExecutedBy()).orElse(null);
            if (u != null) {
                order.setExecutedByName(u.getName());
            }
        }
        return order;
    }

    private InpatientOrder fillNames(InpatientOrder order) {
        return fillNames(order, null, null);
    }
}
