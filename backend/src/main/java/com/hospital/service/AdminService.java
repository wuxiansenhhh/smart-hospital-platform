package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Department;
import com.hospital.domain.Doctor;
import com.hospital.domain.Schedule;
import com.hospital.domain.User;
import com.hospital.domain.enums.Role;
import com.hospital.domain.enums.TimeSlot;
import com.hospital.dto.UserVO;
import com.hospital.repository.DepartmentRepository;
import com.hospital.repository.DoctorRepository;
import com.hospital.repository.ScheduleRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 系统管理服务：用户 / 科室 / 医生 / 排班管理（ADMIN）。
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;
    private final ScheduleRepository scheduleRepository;

    // ---------- 用户管理 ----------

    @Transactional(readOnly = true)
    public List<UserVO> listUsers() {
        return userRepository.findAll().stream().map(UserVO::from).collect(java.util.stream.Collectors.toList());
    }

    @Transactional
    public UserVO createUser(String username, String name, Role role, Long doctorId, String password) {
        if (username == null || username.trim().isEmpty()) {
            throw new BusinessException("用户名不能为空");
        }
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException("用户名已存在：" + username);
        }
        User u = new User();
        u.setUsername(username.trim());
        u.setName(name == null || name.trim().isEmpty() ? username : name.trim());
        u.setRole(role == null ? Role.DOCTOR : role);
        u.setDoctorId(doctorId);
        String pwd = password == null || password.trim().isEmpty() ? "123456" : password;
        String salt = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        u.setPasswordHash(salt + ":" + AuthService.hashPassword(pwd, salt));
        return UserVO.from(userRepository.save(u));
    }

    /** 启用/停用切换。 */
    @Transactional
    public UserVO toggleUser(Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new BusinessException(404, "用户不存在"));
        u.setStatus(u.getStatus() != null && u.getStatus() == 1 ? 0 : 1);
        return UserVO.from(userRepository.save(u));
    }

    @Transactional
    public void resetPassword(Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new BusinessException(404, "用户不存在"));
        String salt = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        u.setPasswordHash(salt + ":" + AuthService.hashPassword("123456", salt));
        userRepository.save(u);
    }

    // ---------- 科室管理 ----------

    @Transactional(readOnly = true)
    public List<Department> listAllDepartments() {
        return departmentRepository.findAll();
    }

    @Transactional
    public Department createDepartment(String code, String name, String category, String location, String intro) {
        if (code == null || code.trim().isEmpty()) {
            throw new BusinessException("科室编码不能为空");
        }
        if (departmentRepository.existsByCode(code)) {
            throw new BusinessException("科室编码已存在：" + code);
        }
        Department d = new Department();
        d.setCode(code.trim());
        d.setName(name == null || name.trim().isEmpty() ? code : name.trim());
        d.setCategory(category);
        d.setLocation(location);
        d.setIntro(intro);
        d.setStatus(1);
        return departmentRepository.save(d);
    }

    @Transactional
    public Department toggleDepartment(Long id) {
        Department d = departmentRepository.findById(id).orElseThrow(() -> new BusinessException(404, "科室不存在"));
        d.setStatus(d.getStatus() != null && d.getStatus() == 1 ? 0 : 1);
        return departmentRepository.save(d);
    }

    // ---------- 医生管理 ----------

    @Transactional(readOnly = true)
    public List<Doctor> listAllDoctors() {
        return doctorRepository.findAll();
    }

    @Transactional
    public Doctor createDoctor(Long deptId, String name, String title, Integer gender, String intro) {
        if (deptId == null) {
            throw new BusinessException("所属科室不能为空");
        }
        if (name == null || name.trim().isEmpty()) {
            throw new BusinessException("医生姓名不能为空");
        }
        Doctor d = new Doctor();
        d.setDeptId(deptId);
        d.setName(name.trim());
        d.setTitle(title);
        d.setGender(gender == null ? 1 : gender);
        d.setIntro(intro);
        d.setStatus(1);
        return doctorRepository.save(d);
    }

    // ---------- 排班管理 ----------

    /** 按日期查全院号源。 */
    @Transactional(readOnly = true)
    public List<Schedule> listSchedulesByDate(LocalDate date) {
        return scheduleRepository.findByVisitDateOrderByTimeSlotAsc(date);
    }

    /**
     * 为医生生成未来 days 天排班（上午/下午各 quota 个号），已存在的医生+日期+时段自动跳过。
     *
     * @return 新增号源条数
     */
    @Transactional
    public int generateSchedules(Long doctorId, int days, int quota, BigDecimal fee) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new BusinessException(404, "医生不存在"));
        if (days < 1 || days > 30) {
            throw new BusinessException("生成天数需在 1-30 之间");
        }
        if (quota < 1 || quota > 100) {
            throw new BusinessException("每时段号源量需在 1-100 之间");
        }
        LocalDate today = LocalDate.now();
        List<Schedule> existing = scheduleRepository
                .findByDoctorIdAndVisitDateBetweenOrderByVisitDateAscTimeSlotAsc(doctorId, today, today.plusDays(days));
        int created = 0;
        for (int i = 0; i < days; i++) {
            LocalDate date = today.plusDays(i);
            for (TimeSlot slot : TimeSlot.values()) {
                boolean exists = existing.stream()
                        .anyMatch(s -> s.getVisitDate().equals(date) && s.getTimeSlot() == slot);
                if (exists) {
                    continue;
                }
                Schedule s = new Schedule();
                s.setDoctorId(doctorId);
                s.setDeptId(doctor.getDeptId());
                s.setVisitDate(date);
                s.setTimeSlot(slot);
                s.setTotalQuota(quota);
                s.setBookedCount(0);
                s.setFee(fee == null ? BigDecimal.valueOf(50) : fee);
                s.setStatus(1);
                scheduleRepository.save(s);
                created++;
            }
        }
        return created;
    }
}
