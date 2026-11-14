package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.ApacheScore;
import com.hospital.domain.PatientVital;
import com.hospital.domain.Patient;
import com.hospital.repository.ApacheScoreRepository;
import com.hospital.repository.PatientRepository;
import com.hospital.repository.PatientVitalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

/**
 * ICU 重症监护服务：生命体征记录 + APACHE II / SOFA / qSOFA 评分 + 脓毒症预警。
 */
@Service
@RequiredArgsConstructor
public class IcuService {

    private final PatientVitalRepository vitalRepository;
    private final ApacheScoreRepository scoreRepository;
    private final PatientRepository patientRepository;

    // ---------- 生命体征 ----------

    @Transactional
    public PatientVital saveVital(PatientVital vital) {
        if (vital.getPatientId() == null) {
            throw new BusinessException("患者 ID 不能为空");
        }
        // 脓毒症预警（保存时触发）
        checkSepsisRisk(vital);
        return vitalRepository.save(vital);
    }

    @Transactional(readOnly = true)
    public List<PatientVital> listVitals(Long patientId) {
        return vitalRepository.findByPatientIdOrderByRecordedAtDesc(patientId);
    }

    @Transactional(readOnly = true)
    public PatientVital latestVital(Long patientId) {
        return vitalRepository.findFirstByPatientIdOrderByRecordedAtDesc(patientId);
    }

    // ---------- 评分 ----------

    /** 手动录入/修改评分。 */
    @Transactional
    public ApacheScore saveScore(ApacheScore score) {
        ApacheScore saved = scoreRepository.save(score);
        if (score.getSepsisRisk() == null) {
            saved.setSepsisRisk(computeSepsisRisk(score));
            scoreRepository.save(saved);
        }
        return saved;
    }

    /** 自动根据最新生命体征计算 APACHE II / qSOFA / SOFA。 */
    @Transactional
    public ApacheScore autoScore(Long patientId) {
        PatientVital latest = vitalRepository.findFirstByPatientIdOrderByRecordedAtDesc(patientId);
        if (latest == null) {
            throw new BusinessException("暂无生命体征记录，无法评分");
        }
        Patient patient = patientRepository.findById(patientId).orElse(null);

        ApacheScore score = new ApacheScore();
        score.setPatientId(patientId);
        score.setGcs(latest.getGcs() != null ? latest.getGcs() : computeGcs(latest.getConsciousness()));

        int aps = computeAps(latest);
        int agePoints = patient != null ? computeAgePoints(patient.getBirthDate()) : 0;
        score.setAps(aps);
        score.setAgePoints(agePoints);
        score.setApacheIi(aps + agePoints);

        score.setQsofa(computeQsofa(latest));
        score.setSofa(computeSofa(latest));
        score.setSepsisRisk(computeSepsisRisk(score));

        return scoreRepository.save(score);
    }

    @Transactional(readOnly = true)
    public List<ApacheScore> listScores(Long patientId) {
        return scoreRepository.findByPatientIdOrderByScoredAtDesc(patientId);
    }

    // ---------- 脓毒症预警 ----------

    /**
     * 基于最新生命体征判断是否疑似脓毒症（qSOFA >= 2）。
     */
    @Transactional(readOnly = true)
    public List<String> sepsisAlerts() {
        // 返回空列表——前端可按需展示；完整预警需要全量患者数据，暂用存储过程/定时任务替代
        return new ArrayList<>();
    }

    // ---------- 评分算法 ----------

    /** APACHE II 急性生理评分（简化版，只算 APS 核心项）。 */
    private int computeAps(PatientVital v) {
        int score = 0;
        // 体温（腋下℃）
        if (v.getTemp() != null) {
            double t = v.getTemp();
            if (t >= 41.0) score += 4;
            else if (t >= 39.0) score += 3;
            else if (t >= 38.5) score += 1;
            else if (t >= 36.0) score += 0;
            else if (t >= 34.0) score += 1;
            else if (t >= 32.0) score += 2;
            else score += 4;
        }
        // MAP
        if (v.getMap() != null) {
            int m = v.getMap();
            if (m >= 160) score += 4;
            else if (m >= 130) score += 3;
            else if (m >= 110) score += 2;
            else if (m >= 70) score += 0;
            else if (m >= 50) score += 2;
            else score += 4;
        } else if (v.getSbp() != null) {
            int s = v.getSbp();
            if (s >= 180) score += 4;
            else if (s >= 140) score += 3;
            else if (s >= 100) score += 0;
            else if (s >= 70) score += 2;
            else score += 4;
        }
        // 心率
        if (v.getHr() != null) {
            int h = v.getHr();
            if (h >= 180) score += 4;
            else if (h >= 140) score += 3;
            else if (h >= 110) score += 2;
            else if (h >= 70) score += 0;
            else if (h >= 55) score += 1;
            else score += 2;
        }
        // 呼吸
        if (v.getRr() != null) {
            int r = v.getRr();
            if (r >= 50) score += 4;
            else if (r >= 35) score += 3;
            else if (r >= 25) score += 1;
            else if (r >= 12) score += 0;
            else if (r >= 10) score += 1;
            else score += 4;
        }
        // GCS（反向：GCS 越低分越高）
        int gcs = v.getGcs() != null ? v.getGcs() : 15;
        score += (15 - gcs);
        return score;
    }

    private int computeAgePoints(LocalDate birthDate) {
        if (birthDate == null) return 0;
        int age = Period.between(birthDate, LocalDate.now()).getYears();
        if (age >= 65) return 5;
        if (age >= 55) return 3;
        if (age >= 45) return 2;
        return 0;
    }

    /** qSOFA：呼吸>=22 或 SBP<=100 或 意识改变（GCS<15 或 consciousness 非清醒）。 */
    private int computeQsofa(PatientVital v) {
        int s = 0;
        if (v.getRr() != null && v.getRr() >= 22) s++;
        if (v.getSbp() != null && v.getSbp() <= 100) s++;
        boolean altered = false;
        if (v.getGcs() != null && v.getGcs() < 15) altered = true;
        if (v.getConsciousness() != null && !v.getConsciousness().trim().isEmpty()
                && !"清醒".equals(v.getConsciousness()) && !"ALERT".equalsIgnoreCase(v.getConsciousness())) {
            altered = true;
        }
        if (altered) s++;
        return s;
    }

    /** 简化 SOFA：呼吸 + 凝血 + 肝脏 + 循环 + 意识 + 肾脏，每器官 0-4 分。这里只算呼吸/循环/意识/肾脏。 */
    private int computeSofa(PatientVital v) {
        int total = 0;
        // 呼吸（用 RR 代替 PaO2/FiO2）
        if (v.getRr() != null) {
            int r = v.getRr();
            if (r > 40) total += 4;
            else if (r > 30) total += 3;
            else if (r > 20) total += 2;
            else if (r > 12) total += 1;
        }
        // 循环（用 SBP/MAP）
        if (v.getMap() != null) {
            int m = v.getMap();
            if (m < 50) total += 4;
            else if (m < 60) total += 3;
            else if (m < 70) total += 2;
        }
        // 意识（GCS）
        if (v.getGcs() != null) {
            int g = v.getGcs();
            if (g <= 6) total += 4;
            else if (g <= 9) total += 3;
            else if (g <= 12) total += 2;
            else if (g <= 14) total += 1;
        }
        // 肾脏（尿量 ml/hour；4 小时总尿量）
        if (v.getUrineMl() != null) {
            int u = v.getUrineMl();
            if (u < 200) total += 4;
            else if (u < 500) total += 3;
        }
        return total;
    }

    private int computeGcs(String consciousness) {
        if (consciousness == null) return 15;
        String c = consciousness.trim();
        if ("清醒".equals(c) || "ALERT".equalsIgnoreCase(c)) return 15;
        if ("嗜睡".equals(c) || "VERBAL".equalsIgnoreCase(c)) return 13;
        if ("昏睡".equals(c) || "PAIN".equalsIgnoreCase(c)) return 10;
        if ("昏迷".equals(c) || "UNRESPONSIVE".equalsIgnoreCase(c)) return 8;
        return 15;
    }

    /** 根据评分判断脓毒症风险等级。 */
    private String computeSepsisRisk(ApacheScore s) {
        if (s.getSofa() != null && s.getSofa() >= 2) return "HIGH";
        if (s.getQsofa() != null && s.getQsofa() >= 2) return "MEDIUM";
        return "LOW";
    }

    /** 保存生命体征时即时预警（仅更新 note）。 */
    private void checkSepsisRisk(PatientVital v) {
        int q = computeQsofa(v);
        if (q >= 2) {
            String alert = String.format("[脓毒症疑似 qSOFA=%d] ", q);
            v.setNote((alert + (v.getNote() == null ? "" : v.getNote())).substring(0,
                    Math.min(500, (alert + (v.getNote() == null ? "" : v.getNote())).length())));
        }
    }
}
