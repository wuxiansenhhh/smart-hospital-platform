package com.hospital.service;

import com.hospital.domain.Schedule;
import com.hospital.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ScheduleService {

    private final ScheduleRepository scheduleRepository;

    /**
     * 按医生 + 日期范围查询号源。默认查询当天起 7 天。
     */
    @Transactional(readOnly = true)
    public List<Schedule> listByDoctor(Long doctorId, LocalDate from, LocalDate to) {
        if (from == null) {
            from = LocalDate.now();
        }
        if (to == null) {
            to = from.plusDays(7);
        }
        return scheduleRepository.findByDoctorIdAndVisitDateBetweenOrderByVisitDateAscTimeSlotAsc(doctorId, from, to);
    }

    @Transactional(readOnly = true)
    public Schedule get(Long id) {
        return scheduleRepository.findById(id).orElse(null);
    }
}
