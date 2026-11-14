package com.hospital.repository;

import com.hospital.domain.NursingRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NursingRecordRepository extends JpaRepository<NursingRecord, Long> {

    /** 某次住院的护理记录（按记录时间倒序） */
    List<NursingRecord> findByAdmissionIdOrderByRecordTimeDesc(Long admissionId);

    /** 某患者全部护理记录 */
    List<NursingRecord> findByPatientIdOrderByRecordTimeDesc(Long patientId);
}
