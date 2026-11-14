package com.hospital.repository;

import com.hospital.domain.InpatientOrder;
import com.hospital.domain.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InpatientOrderRepository extends JpaRepository<InpatientOrder, Long> {

    /** 某次住院的医嘱（默认按开立时间倒序） */
    List<InpatientOrder> findByAdmissionIdOrderByStartTimeDesc(Long admissionId);

    /** 某患者全部医嘱 */
    List<InpatientOrder> findByPatientIdOrderByStartTimeDesc(Long patientId);

    /** 执行中医嘱（护士站） */
    List<InpatientOrder> findByStatusOrderByStartTimeDesc(OrderStatus status);

    /** 历史医嘱：已停止 / 已作废 / 草稿 */
    List<InpatientOrder> findByStatusInOrderByStartTimeDesc(List<OrderStatus> statuses);
}
