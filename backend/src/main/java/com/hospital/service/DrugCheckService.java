package com.hospital.service;

import com.hospital.domain.Drug;
import com.hospital.domain.DrugInteraction;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.InteractionSeverity;
import com.hospital.dto.DrugCheckResult;
import com.hospital.repository.DrugInteractionRepository;
import com.hospital.repository.DrugRepository;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 合理用药监测服务：药物相互作用 + 过敏史匹配 + 剂量上限审核。
 */
@Service
@RequiredArgsConstructor
public class DrugCheckService {

    private final DrugInteractionRepository interactionRepository;
    private final DrugRepository drugRepository;
    private final PatientRepository patientRepository;

    /** 条目：药品 ID + 本次处方中的日剂量（mg/日） */
    public static class DrugEntry {
        public final Long drugId;
        public final Double dailyDoseMg;

        public DrugEntry(Long drugId, Double dailyDoseMg) {
            this.drugId = drugId;
            this.dailyDoseMg = dailyDoseMg;
        }
    }

    /**
     * 全量审核入口：相互作用 + 剂量 + 过敏史（如果传了 patientId）。
     */
    @Transactional(readOnly = true)
    public DrugCheckResult checkAll(List<DrugEntry> entries, Long patientId) {
        DrugCheckResult result = new DrugCheckResult();
        List<Long> ids = entries.stream().map(e -> e.drugId).collect(Collectors.toList());
        Map<Long, Double> doseMap = new HashMap<>();
        for (DrugEntry e : entries) {
            doseMap.merge(e.drugId, e.dailyDoseMg != null ? e.dailyDoseMg : 0.0, Double::sum);
        }

        List<DrugCheckResult.Warning> warnings = new ArrayList<>();
        warnings.addAll(checkInteractions(ids));
        warnings.addAll(checkDoseLimits(ids, doseMap));
        if (patientId != null) {
            warnings.addAll(checkAllergies(patientId, ids));
        }

        // 去重
        Set<String> seen = new HashSet<>();
        List<DrugCheckResult.Warning> deduped = new ArrayList<>();
        for (DrugCheckResult.Warning w : warnings) {
            String key = (w.getMessage() == null ? "" : w.getMessage()) + "|" + w.getSeverity();
            if (seen.add(key)) deduped.add(w);
        }

        // 按严重程度降序
        deduped.sort((a, b) -> Integer.compare(severityRank(a.getSeverity()), severityRank(b.getSeverity())));

        result.setWarnings(deduped);
        result.setHasHigh(deduped.stream().anyMatch(w -> w.getSeverity() == InteractionSeverity.HIGH));
        result.setHasWarning(!deduped.isEmpty());
        return result;
    }

    /** 兼容旧接口：只做相互作用检查。 */
    @Transactional(readOnly = true)
    public List<DrugCheckResult.Warning> checkInteractions(List<Long> drugIds) {
        if (drugIds == null || drugIds.size() < 2) {
            return new ArrayList<>();
        }
        List<Drug> drugs = drugRepository.findAllById(drugIds);
        Set<Long> drugSet = drugs.stream().map(Drug::getId).collect(Collectors.toSet());
        List<DrugCheckResult.Warning> warnings = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (Drug d : drugs) {
            for (DrugInteraction rule : interactionRepository.findByDrugId(d.getId())) {
                Long partnerId;
                String partnerName;
                String thisName;
                if (rule.getDrugAId().equals(d.getId())) {
                    partnerId = rule.getDrugBId();
                    partnerName = rule.getDrugBName();
                    thisName = rule.getDrugAName();
                } else {
                    partnerId = rule.getDrugAId();
                    partnerName = rule.getDrugAName();
                    thisName = rule.getDrugBName();
                }
                String pairKey = Math.min(d.getId(), partnerId) + "-" + Math.max(d.getId(), partnerId);
                if (!drugSet.contains(partnerId) || !seen.add(pairKey)) continue;

                DrugCheckResult.Warning w = new DrugCheckResult.Warning();
                w.setSeverity(rule.getSeverity());
                w.setDrugA(thisName);
                w.setDrugB(partnerName);
                w.setMechanism(rule.getMechanism());
                w.setRecommendation(rule.getRecommendation());
                w.setMessage(buildMessage(rule.getSeverity(), thisName, partnerName, rule.getRecommendation()));
                warnings.add(w);
            }
        }
        return warnings;
    }

    /**
     * 剂量上限审核：将处方日剂量与药品 dailyMaxDose 比较。
     */
    @Transactional(readOnly = true)
    public List<DrugCheckResult.Warning> checkDoseLimits(List<Long> drugIds, Map<Long, Double> dailyDoseMap) {
        List<DrugCheckResult.Warning> warnings = new ArrayList<>();
        if (drugIds == null || dailyDoseMap == null) return warnings;
        List<Drug> drugs = drugRepository.findAllById(drugIds);
        for (Drug d : drugs) {
            Integer max = d.getDailyMaxDose();
            if (max == null || max <= 0) continue;
            Double actual = dailyDoseMap.get(d.getId());
            if (actual == null || actual <= 0) continue;
            if (actual > max) {
                DrugCheckResult.Warning w = new DrugCheckResult.Warning();
                w.setSeverity(InteractionSeverity.HIGH);
                w.setDrugA(d.getName());
                w.setRecommendation(String.format("日剂量 %.1f mg 超过上限 %d mg/日，请调整剂量或更换药品。", actual, max));
                w.setMessage(String.format("[剂量超限] %s：日剂量 %.1f mg > 上限 %d mg/日", d.getName(), actual, max));
                warnings.add(w);
            } else if (actual > max * 0.8) {
                DrugCheckResult.Warning w = new DrugCheckResult.Warning();
                w.setSeverity(InteractionSeverity.MEDIUM);
                w.setDrugA(d.getName());
                w.setRecommendation(String.format("日剂量 %.1f mg 接近上限 %d mg/日，建议密切监测。", actual, max));
                w.setMessage(String.format("[剂量临界] %s：日剂量 %.1f mg 接近上限 %d mg/日", d.getName(), actual, max));
                warnings.add(w);
            }
        }
        return warnings;
    }

    /**
     * 过敏史审核：将药品 allergyTags 与患者 allergyHistory 做标签匹配。
     */
    @Transactional(readOnly = true)
    public List<DrugCheckResult.Warning> checkAllergies(Long patientId, List<Long> drugIds) {
        List<DrugCheckResult.Warning> warnings = new ArrayList<>();
        if (patientId == null || drugIds == null || drugIds.isEmpty()) return warnings;
        Patient p = patientRepository.findById(patientId).orElse(null);
        if (p == null || p.getAllergyHistory() == null || p.getAllergyHistory().trim().isEmpty()) {
            return warnings;
        }
        Set<String> patientAllergies = splitTags(p.getAllergyHistory());
        if (patientAllergies.isEmpty()) return warnings;

        List<Drug> drugs = drugRepository.findAllById(drugIds);
        for (Drug d : drugs) {
            Set<String> drugTags = splitTags(d.getAllergyTags());
            if (drugTags.isEmpty()) continue;
            for (String tag : drugTags) {
                for (String patientTag : patientAllergies) {
                    if (tag.equalsIgnoreCase(patientTag)
                            || patientTag.toLowerCase().contains(tag.toLowerCase())
                            || tag.toLowerCase().contains(patientTag.toLowerCase())) {
                        DrugCheckResult.Warning w = new DrugCheckResult.Warning();
                        w.setSeverity(InteractionSeverity.HIGH);
                        w.setDrugA(d.getName());
                        w.setRecommendation(String.format("患者对 %s 过敏，禁止使用 %s！", patientTag, d.getName()));
                        w.setMessage(String.format("[过敏禁忌] 患者对「%s」过敏，药品「%s」含有此标签", patientTag, d.getName()));
                        warnings.add(w);
                        break;
                    }
                }
            }
        }
        return warnings;
    }

    private static Set<String> splitTags(String tags) {
        Set<String> set = new HashSet<>();
        if (tags == null) return set;
        for (String s : tags.split("[,，、;；\\s]+")) {
            String t = s.trim();
            if (!t.isEmpty()) set.add(t);
        }
        return set;
    }

    private static String buildMessage(InteractionSeverity s, String a, String b, String rec) {
        String levelLabel;
        switch (s) {
            case HIGH: levelLabel = "禁忌"; break;
            case MEDIUM: levelLabel = "中等风险"; break;
            default: levelLabel = "轻微";
        }
        return String.format("[%s] %s + %s：%s", levelLabel, a, b, rec);
    }

    private static int severityRank(InteractionSeverity s) {
        switch (s) {
            case HIGH: return 0;
            case MEDIUM: return 1;
            default: return 2;
        }
    }
}
