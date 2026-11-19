package com.hospital.phase62;

import com.hospital.domain.Bed;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.EmergencyBedStatusLog;
import com.hospital.domain.User;
import com.hospital.domain.enums.BedStatus;
import com.hospital.domain.enums.Role;
import com.hospital.init.EmergencyBedDemoSeeder;
import com.hospital.repository.BedRepository;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.EmergencyBedStatusLogRepository;
import com.hospital.repository.EmergencyObservationRepository;
import com.hospital.repository.EmergencyTriageRepository;
import com.hospital.repository.EmergencyVisitRepository;
import com.hospital.repository.InpatientAdmissionRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/**
 * 6.2C：Seeder 整批事务的回滚验证。
 *
 * <p>测试自身<b>不</b>开启外层事务（{@code NOT_SUPPORTED}），并通过 Spring 代理调用
 * Seeder Bean，确保异常真正触发 Seeder 自身事务回滚，而不是被测试事务掩盖。</p>
 *
 * <p>故障注入点：最后一步的状态日志写入。异常发生后，床位、患者、分诊、就诊、留观、
 * 住院记录以及预置住院床的 OCCUPIED 副作用都必须整体回滚。</p>
 */
@DataJpaTest
@ActiveProfiles("demo")
@Import(EmergencyBedDemoSeeder.class)
@TestPropertySource(properties = {
        "app.demo-data.enabled=true",
        "app.demo-data.zone=Asia/Shanghai",
        "spring.datasource.url=jdbc:h2:mem:hospital-demo-rollback;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedDemoSeederRollbackTest {

    @Autowired
    private EmergencyBedDemoSeeder seeder;
    @Autowired
    private EmergencyBedRepository bedRepository;
    @Autowired
    private PatientRepository patientRepository;
    @Autowired
    private EmergencyTriageRepository triageRepository;
    @Autowired
    private EmergencyVisitRepository visitRepository;
    @Autowired
    private EmergencyObservationRepository observationRepository;
    @Autowired
    private InpatientAdmissionRepository admissionRepository;
    @Autowired
    private BedRepository inpatientBedRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private DoctorRepository doctorRepository;
    @Autowired
    private UserRepository userRepository;

    @MockBean
    private EmergencyBedStatusLogRepository logRepository;

    private Long inpatientBedId;

    @BeforeEach
    void setUp() {
        Department internal = department("IN", "内科");
        Department emergency = department("EM", "急诊科");
        doctor(internal.getId(), "演示内科医生");
        doctor(emergency.getId(), "演示急诊医生");

        User nurse = new User();
        nurse.setUsername("nurse1");
        nurse.setPasswordHash("salt:hash");
        nurse.setName("演示护士");
        nurse.setRole(Role.NURSE);
        nurse.setStatus(1);
        userRepository.save(nurse);

        Bed bed = new Bed();
        bed.setBedNo("IN-001");
        bed.setWardName("内科一病区");
        bed.setDeptId(internal.getId());
        bed.setDeptName("内科");
        bed.setGenderLimit(0);
        bed.setStatus(BedStatus.EMPTY);
        inpatientBedId = inpatientBedRepository.save(bed).getId();
    }

    @Test
    @DisplayName("最后一步写日志失败：整批演示数据与住院床占用全部回滚")
    void failureAtLastStepRollsBackWholeBatch() {
        doThrow(new IllegalStateException("模拟最后一步状态日志写入失败"))
                .when(logRepository).save(any(EmergencyBedStatusLog.class));

        assertThrows(IllegalStateException.class, () -> seeder.run());

        assertEquals(0, bedRepository.count(), "急诊床位必须整体回滚");
        assertEquals(0, patientRepository.count(), "演示患者必须整体回滚");
        assertEquals(0, triageRepository.count(), "分诊记录必须整体回滚");
        assertEquals(0, visitRepository.count(), "就诊记录必须整体回滚");
        assertEquals(0, observationRepository.count(), "留观记录必须整体回滚");
        assertEquals(0, admissionRepository.count(), "住院记录必须整体回滚");

        Bed bed = inpatientBedRepository.findById(inpatientBedId).orElse(null);
        assertEquals(BedStatus.EMPTY, bed == null ? null : bed.getStatus(), "预置住院床必须回滚为 EMPTY");
        assertNull(bed == null ? null : bed.getOccupiedBy(), "预置住院床不得残留占用患者");
    }

    private Department department(String code, String name) {
        return departmentRepository.findAll().stream()
                .filter(d -> name.equals(d.getName()))
                .findFirst()
                .orElseGet(() -> {
                    Department dept = new Department();
                    dept.setCode(code);
                    dept.setName(name);
                    dept.setCategory(name);
                    dept.setStatus(1);
                    return departmentRepository.save(dept);
                });
    }

    private Doctor doctor(Long deptId, String name) {
        Doctor doctor = new Doctor();
        doctor.setDeptId(deptId);
        doctor.setName(name);
        doctor.setTitle("主治医师");
        doctor.setStatus(1);
        return doctorRepository.save(doctor);
    }
}
