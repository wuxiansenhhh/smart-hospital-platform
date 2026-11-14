package com.hospital.repository;

import com.hospital.domain.InpatientAdmission;
import com.hospital.domain.enums.AdmissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InpatientAdmissionRepository extends JpaRepository<InpatientAdmission, Long> {

    /** 在院患者列表（含已入院与在院） */
    List<InpatientAdmission> findByStatusInOrderByAdmissionTimeDesc(List<AdmissionStatus> statuses);

    /** 某患者的住院记录 */
    List<InpatientAdmission> findByPatientIdOrderByAdmissionTimeDesc(Long patientId);

    /** 某床位的占用记录 */
    List<InpatientAdmission> findByBedIdAndStatusInOrderByAdmissionTimeDesc(Long bedId, List<AdmissionStatus> statuses);
}
