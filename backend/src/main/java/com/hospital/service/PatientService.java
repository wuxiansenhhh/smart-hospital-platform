package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Patient;
import com.hospital.dto.PatientCreateRequest;
import com.hospital.dto.PatientVO;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 患者服务：建档（身份证号幂等）、查询、敏感信息脱敏。
 */
@Service
@RequiredArgsConstructor
public class PatientService {

    private final PatientRepository patientRepository;

    /**
     * 建档：身份证号已存在则返回既有患者（幂等），否则新建。
     */
    @Transactional
    public PatientVO createOrGet(PatientCreateRequest req) {
        return patientRepository.findByIdCard(req.getIdCard())
                .map(this::toVO)
                .orElseGet(() -> {
                    Patient p = new Patient();
                    p.setName(req.getName());
                    p.setGender(req.getGender());
                    p.setIdCard(req.getIdCard());
                    p.setPhone(req.getPhone());
                    p.setAddress(req.getAddress());
                    p.setBirthDate(deriveBirthDate(req.getIdCard()));
                    return toVO(patientRepository.save(p));
                });
    }

    @Transactional(readOnly = true)
    public PatientVO get(Long id) {
        Patient p = patientRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        return toVO(p);
    }

    /** 按姓名/身份证号模糊搜索（最多 50 条）。 */
    @Transactional(readOnly = true)
    public List<PatientVO> search(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return patientRepository.findTop50ByNameContainingOrIdCardContainingOrderByIdDesc("", "")
                    .stream().map(this::toVO).collect(Collectors.toList());
        }
        return patientRepository.findTop50ByNameContainingOrIdCardContainingOrderByIdDesc(kw, kw)
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Patient getEntity(Long id) {
        return patientRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
    }

    public PatientVO toVO(Patient p) {
        return new PatientVO(
                p.getId(),
                p.getName(),
                p.getGender(),
                maskIdCard(p.getIdCard()),
                maskPhone(p.getPhone()),
                p.getBirthDate(),
                p.getAddress(),
                p.getCreatedAt());
    }

    /** 由身份证号派生出生日期（第 7-14 位为 YYYYMMDD）。 */
    private static LocalDate deriveBirthDate(String idCard) {
        try {
            return LocalDate.parse(idCard.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE);
        } catch (Exception e) {
            return null;
        }
    }

    /** 身份证号脱敏：前 6 位 + ******** + 后 4 位。 */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 10) {
            return idCard;
        }
        return idCard.substring(0, 6) + "********" + idCard.substring(idCard.length() - 4);
    }

    /** 手机号脱敏：前 3 位 + **** + 后 4 位。 */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
