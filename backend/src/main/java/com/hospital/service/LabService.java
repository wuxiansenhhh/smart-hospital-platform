package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.LabCriticalConfig;
import com.hospital.domain.LabResult;
import com.hospital.domain.LabSpecimen;
import com.hospital.domain.Patient;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.LabCriticalConfigRepository;
import com.hospital.repository.LabResultRepository;
import com.hospital.repository.LabSpecimenRepository;
import com.hospital.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * LIS 检验服务：标本管理、仪器联机（模拟）、危急值、结果审核发布、质控数据。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LabService {

    private final LabSpecimenRepository specimenRepository;
    private final LabResultRepository resultRepository;
    private final LabCriticalConfigRepository criticalConfigRepository;
    private final ExamRequestRepository examRequestRepository;
    private final PatientRepository patientRepository;

    // ========== 标本管理 ==========

    /** 采集标本并生成条码 */
    @Transactional
    public LabSpecimen collect(Long requestId, String specimenType, String collectionPerson) {
        ExamRequest exam = examRequestRepository.findById(requestId)
                .orElseThrow(() -> new BusinessException(404, "检验申请不存在"));

        LabSpecimen specimen = new LabSpecimen();
        specimen.setRequestId(requestId);
        specimen.setPatientId(exam.getPatientId());
        specimen.setSpecimenType(specimenType);
        specimen.setSpecimenCode(generateBarcode());
        specimen.setCollectionTime(LocalDateTime.now());
        specimen.setCollectionPerson(collectionPerson);
        specimen.setStatus("COLLECTED");
        specimenRepository.save(specimen);

        // 同步更新申请状态
        exam.setStatus(ExamStatus.COLLECTED);
        examRequestRepository.save(exam);
        fillNames(specimen);
        return specimen;
    }

    /** 核收标本 */
    @Transactional
    public LabSpecimen receive(Long specimenId, String receivePerson) {
        LabSpecimen s = specimenRepository.findById(specimenId)
                .orElseThrow(() -> new BusinessException(404, "标本不存在"));
        if (!"COLLECTED".equals(s.getStatus())) {
            throw new BusinessException("当前状态不可核收: " + s.getStatus());
        }
        s.setStatus("RECEIVED");
        s.setReceiveTime(LocalDateTime.now());
        s.setReceivePerson(receivePerson);
        specimenRepository.save(s);

        ExamRequest exam = examRequestRepository.findById(s.getRequestId()).orElse(null);
        if (exam != null) {
            exam.setStatus(ExamStatus.RECEIVED);
            examRequestRepository.save(exam);
        }
        fillNames(s);
        return s;
    }

    /** 退回标本 */
    @Transactional
    public LabSpecimen reject(Long specimenId, String reason) {
        LabSpecimen s = specimenRepository.findById(specimenId)
                .orElseThrow(() -> new BusinessException(404, "标本不存在"));
        s.setStatus("REJECTED");
        s.setRejectReason(reason);
        specimenRepository.save(s);
        fillNames(s);
        return s;
    }

    /** 标本列表 */
    @Transactional(readOnly = true)
    public List<LabSpecimen> listSpecimens(String status) {
        List<LabSpecimen> list;
        if (status == null || status.isEmpty()) {
            list = specimenRepository.findAll();
        } else {
            list = specimenRepository.findByStatusOrderByCreatedAtAsc(status);
        }
        return list.stream().peek(this::fillNames).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public LabSpecimen getSpecimen(Long id) {
        LabSpecimen s = specimenRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "标本不存在"));
        fillNames(s);
        return s;
    }

    // ========== 检验结果（模拟仪器联机） ==========

    /** 模拟仪器生成结果：根据申请单 itemName 智能推断项目 */
    @Transactional
    public List<LabResult> generateResults(Long requestId) {
        ExamRequest exam = examRequestRepository.findById(requestId)
                .orElseThrow(() -> new BusinessException(404, "检验申请不存在"));

        // 找到该申请的第一个标本
        List<LabSpecimen> specimens = specimenRepository.findByRequestId(requestId);
        if (specimens.isEmpty()) {
            throw new BusinessException("请先采集标本");
        }
        LabSpecimen specimen = specimens.get(0);

        // 推断检验项目
        List<TestItemTemplate> items = inferItems(exam.getItemName());
        LocalDateTime now = LocalDateTime.now();

        List<LabResult> results = new ArrayList<>();
        for (TestItemTemplate t : items) {
            LabResult r = new LabResult();
            r.setRequestId(requestId);
            r.setSpecimenId(specimen.getId());
            r.setTestItem(t.item);
            r.setUnit(t.unit);
            r.setReferenceRange(t.refRange);

            // 生成随机值（有一定概率异常）
            String[] generated = simulateValue(t);
            r.setResultValue(generated[0]);
            r.setFlag(generated[1]);
            r.setResultTime(now);
            r.setResultBy("仪器联机·自动");

            // 危急值检测
            checkAndMarkCritical(r);

            results.add(resultRepository.save(r));
        }

        // 更新状态
        specimen.setStatus("COMPLETED");
        specimenRepository.save(specimen);
        exam.setStatus(ExamStatus.IN_PROGRESS);
        examRequestRepository.save(exam);

        return results;
    }

    /** 手工录入结果 */
    @Transactional
    public LabResult manualInput(Long requestId, String testItem, String value,
                                 String unit, String refRange, Long specimenId) {
        LabResult r = new LabResult();
        r.setRequestId(requestId);
        r.setSpecimenId(specimenId);
        r.setTestItem(testItem);
        r.setResultValue(value);
        r.setUnit(unit);
        r.setReferenceRange(refRange);
        r.setResultTime(LocalDateTime.now());

        // 自动判 H/L
        if (refRange != null && !refRange.isEmpty()) {
            try {
                String[] parts = refRange.split("[-,~—]");
                if (parts.length == 2) {
                    double lo = Double.parseDouble(parts[0].trim());
                    double hi = Double.parseDouble(parts[1].trim());
                    double v = Double.parseDouble(value.trim());
                    if (v > hi) r.setFlag("H");
                    else if (v < lo) r.setFlag("L");
                }
            } catch (NumberFormatException ignored) {}
        }
        checkAndMarkCritical(r);
        return resultRepository.save(r);
    }

    /** 获取某申请的所有结果 */
    @Transactional(readOnly = true)
    public List<LabResult> listResultsByRequest(Long requestId) {
        return resultRepository.findByRequestIdOrderByIdAsc(requestId);
    }

    @Transactional(readOnly = true)
    public LabResult getResult(Long id) {
        return resultRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "结果不存在"));
    }

    /** 审核结果 */
    @Transactional
    public LabResult reviewResult(Long id, Long reviewerId) {
        LabResult r = resultRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "结果不存在"));
        r.setStatus("REVIEWED");
        r.setResultBy("审核人:" + reviewerId);
        return resultRepository.save(r);
    }

    /** 发布结果（整申请单） */
    @Transactional
    public ExamRequest releaseRequest(Long requestId, Long operatorId) {
        List<LabResult> results = resultRepository.findByRequestIdOrderByIdAsc(requestId);
        if (results.isEmpty()) {
            throw new BusinessException("无结果可发布");
        }
        for (LabResult r : results) {
            if ("PENDING".equals(r.getStatus())) {
                r.setStatus("REVIEWED");
            }
            if (!"RELEASED".equals(r.getStatus())) {
                r.setStatus("RELEASED");
            }
        }
        resultRepository.saveAll(results);

        // 同步更新申请单
        ExamRequest exam = examRequestRepository.findById(requestId).orElse(null);
        if (exam != null) {
            StringBuilder conclusion = new StringBuilder();
            int criticalCount = 0;
            for (LabResult r : results) {
                if (Boolean.TRUE.equals(r.getIsCritical())) criticalCount++;
                if (r.getFlag() != null && !r.getFlag().isEmpty()) {
                    conclusion.append(r.getTestItem()).append(" ")
                            .append(r.getResultValue()).append(r.getFlag()).append("; ");
                }
            }
            if (criticalCount > 0) {
                conclusion.insert(0, "⚠ 危急值" + criticalCount + "项; ");
            }
            exam.setReportConclusion(conclusion.length() > 300
                    ? conclusion.substring(0, 300) : conclusion.toString());
            exam.setReportText(conclusion.toString());
            exam.setReporterId(operatorId);
            exam.setReportedAt(LocalDateTime.now());
            exam.setStatus(ExamStatus.REPORTED);
            examRequestRepository.save(exam);
        }
        return exam;
    }

    // ========== 危急值 ==========

    /** 检查某申请单是否有危急值 */
    @Transactional(readOnly = true)
    public List<LabResult> checkCritical(Long requestId) {
        List<LabResult> results = resultRepository.findByRequestIdOrderByIdAsc(requestId);
        return results.stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsCritical()))
                .collect(Collectors.toList());
    }

    /** 获取所有未处理危急值 */
    @Transactional(readOnly = true)
    public List<LabResult> listUnsentCritical() {
        return resultRepository.findByIsCriticalTrueAndCriticalAlertSentFalse();
    }

    /** 发送危急值通知（标记已发送，返回通知内容） */
    @Transactional
    public Map<String, Object> notifyCritical(Long resultId) {
        LabResult r = resultRepository.findById(resultId)
                .orElseThrow(() -> new BusinessException(404, "结果不存在"));
        if (!Boolean.TRUE.equals(r.getIsCritical())) {
            throw new BusinessException("该结果非危急值");
        }
        r.setCriticalAlertSent(true);
        resultRepository.save(r);

        ExamRequest exam = examRequestRepository.findById(r.getRequestId()).orElse(null);
        Patient p = exam != null
                ? patientRepository.findById(exam.getPatientId()).orElse(null) : null;

        Map<String, Object> notify = new HashMap<>();
        notify.put("testItem", r.getTestItem());
        notify.put("value", r.getResultValue() + " " + r.getUnit());
        notify.put("patientName", p != null ? p.getName() : "");
        notify.put("patientId", r.getRequestId());
        notify.put("sentAt", LocalDateTime.now().toString());
        log.warn("⚠ 危急值通知已发送: {} = {}", r.getTestItem(), r.getResultValue());
        return notify;
    }

    // ========== 危急值配置 ==========

    public List<LabCriticalConfig> listCriticalConfigs() {
        return criticalConfigRepository.findByIsActiveTrue();
    }

    // ========== 质控数据（Levey-Jennings 图用） ==========

    /** 返回模拟质控数据：20 个测定值 + 均值 + SD + 失控点 */
    @Transactional(readOnly = true)
    public Map<String, Object> getQualityControl(String testItem) {
        List<LabResult> all = resultRepository.findAll();

        // 过滤出指定项目的历史结果（最近 20 条）
        List<LabResult> matched = all.stream()
                .filter(r -> testItem.equals(r.getTestItem()) || testItem == null)
                .collect(Collectors.toList());

        // 如果不够则用种子模拟
        List<Map<String, Object>> points = new ArrayList<>();
        if (matched.size() >= 5) {
            // 计算均值和 SD
            double sum = 0;
            double[] vals = new double[matched.size()];
            for (int i = 0; i < matched.size(); i++) {
                try {
                    double v = Double.parseDouble(matched.get(i).getResultValue().split("[^\\d.\\-]")[0]);
                    vals[i] = v;
                    sum += v;
                } catch (Exception e) { vals[i] = 0; }
            }
            double mean = sum / vals.length;
            double variance = 0;
            for (double v : vals) variance += (v - mean) * (v - mean);
            double sd = Math.sqrt(variance / vals.length);

            for (int i = 0; i < vals.length; i++) {
                Map<String, Object> pt = new HashMap<>();
                pt.put("seq", i + 1);
                pt.put("value", vals[i]);
                pt.put("isOutOfControl", Math.abs(vals[i] - mean) > 3 * sd);
                points.add(pt);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("testItem", testItem != null ? testItem : "全部");
            result.put("mean", mean);
            result.put("sd", sd);
            result.put("ucl", mean + 2 * sd);
            result.put("lcl", mean - 2 * sd);
            result.put("ucl3", mean + 3 * sd);
            result.put("lcl3", mean - 3 * sd);
            result.put("points", points);
            return result;
        }

        // 没有足够数据 → 返回种子模拟数据
        return seedQcData(testItem != null ? testItem : "K+");
    }

    // ========== 内部工具 ==========

    private void checkAndMarkCritical(LabResult r) {
        Optional<LabCriticalConfig> cfg = criticalConfigRepository
                .findByTestItemAndIsActiveTrue(r.getTestItem());
        if (!cfg.isPresent()) return;
        try {
            BigDecimal v = new BigDecimal(r.getResultValue().split("[^\\d.\\-]")[0]);
            LabCriticalConfig c = cfg.get();
            boolean critical = false;
            if (c.getLowThreshold() != null && v.compareTo(c.getLowThreshold()) < 0) critical = true;
            if (c.getHighThreshold() != null && v.compareTo(c.getHighThreshold()) > 0) critical = true;
            r.setIsCritical(critical);
        } catch (NumberFormatException ignored) {}
    }

    private void fillNames(LabSpecimen s) {
        patientRepository.findById(s.getPatientId())
                .ifPresent(p -> s.setPatientName(p.getName()));
        examRequestRepository.findById(s.getRequestId())
                .ifPresent(e -> s.setItemName(e.getItemName()));
    }

    private String generateBarcode() {
        return "B" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
    }

    /** 推断检验项目（itemName → 项目模板） */
    private List<TestItemTemplate> inferItems(String itemName) {
        List<TestItemTemplate> items = new ArrayList<>();
        if (itemName == null) itemName = "";

        if (itemName.contains("血常规") || itemName.contains("五分类") || itemName.contains("CBC")) {
            items.add(new TestItemTemplate("白细胞计数(WBC)", "×10^9/L", "3.5-9.5", 5.0, 10.0));
            items.add(new TestItemTemplate("红细胞计数(RBC)", "×10^12/L", "男:4.3-5.8 / 女:3.8-5.1", 4.5, 5.5));
            items.add(new TestItemTemplate("血红蛋白(Hb)", "g/L", "男:130-175 / 女:115-150", 120, 160));
            items.add(new TestItemTemplate("血小板计数(PLT)", "×10^9/L", "125-350", 150, 300));
            items.add(new TestItemTemplate("中性粒细胞比例", "%", "40-75", 45, 70));
        } else if (itemName.contains("生化") || itemName.contains("肝功能") || itemName.contains("肾功能")) {
            items.add(new TestItemTemplate("谷丙转氨酶(ALT)", "U/L", "9-50", 30, 60));
            items.add(new TestItemTemplate("谷草转氨酶(AST)", "U/L", "15-40", 25, 45));
            items.add(new TestItemTemplate("肌酐(Cr)", "μmol/L", "男:57-97 / 女:41-81", 50, 90));
            items.add(new TestItemTemplate("尿素氮(BUN)", "mmol/L", "2.9-8.2", 3.5, 7.0));
            items.add(new TestItemTemplate("钾(K+)", "mmol/L", "3.5-5.5", 3.8, 5.2));
            items.add(new TestItemTemplate("钠(Na+)", "mmol/L", "137-147", 138, 145));
            items.add(new TestItemTemplate("葡萄糖(GLU)", "mmol/L", "3.9-6.1", 4.5, 6.0));
            items.add(new TestItemTemplate("总胆固醇(TC)", "mmol/L", "<5.2", 3.5, 5.0));
            items.add(new TestItemTemplate("甘油三酯(TG)", "mmol/L", "<1.7", 0.8, 1.6));
        } else if (itemName.contains("尿常规") || itemName.contains("尿")) {
            items.add(new TestItemTemplate("尿蛋白", "", "阴性", 0.01, 0.05));
            items.add(new TestItemTemplate("尿糖", "", "阴性", 0.5, 1.5));
            items.add(new TestItemTemplate("尿潜血", "", "阴性", 0.01, 0.03));
        } else if (itemName.contains("心肌") || itemName.contains("肌钙蛋白")) {
            items.add(new TestItemTemplate("肌钙蛋白I(cTnI)", "ng/mL", "<0.04", 0.02, 0.1));
            items.add(new TestItemTemplate("肌酸激酶同工酶(CK-MB)", "U/L", "0-25", 5, 30));
            items.add(new TestItemTemplate("乳酸脱氢酶(LDH)", "U/L", "109-245", 150, 280));
        } else {
            items.add(new TestItemTemplate(itemName + "-项目1", "", "", 50, 150));
        }
        return items;
    }

    /** 模拟仪器生成：在 ref 范围内，但有 15% 概率 H，5% 概率 L，3% 概率危急值 */
    private String[] simulateValue(TestItemTemplate t) {
        double v = t.mean + (Math.random() - 0.5) * 2 * t.spread;
        String flag = "";

        double hi = t.mean + t.spread * 0.8;
        double lo = t.mean - t.spread * 0.8;
        if (Math.random() < 0.15) { v = hi + t.spread * 0.3; flag = "H"; }
        else if (Math.random() < 0.08) { v = lo - t.spread * 0.3; flag = "L"; }

        // 危急值注入：钾(K+) 非常低概率危急
        if (t.item.contains("钾(K+)") || t.item.contains("钾")) {
            if (Math.random() < 0.12) { v = 6.5 + Math.random(); flag = "H"; }  // 高钾危急
        }
        if (t.item.contains("葡萄糖") || t.item.contains("GLU")) {
            if (Math.random() < 0.1) { v = 2.0 + Math.random(); flag = "L"; }   // 低血糖危急
        }
        if (t.item.contains("肌钙蛋白") || t.item.contains("cTnI")) {
            if (Math.random() < 0.15) { v = 3.2 + Math.random() * 5; flag = "H"; } // 心肌损伤
        }

        String str;
        if (Math.abs(v) < 10) str = String.format("%.2f", v);
        else str = String.format("%.1f", v);
        return new String[]{str, flag};
    }

    /** 质控种子：返回 20 点，其中 1-2 个超标 */
    private Map<String, Object> seedQcData(String testItem) {
        double mean = 0, sd = 0;
        if (testItem.contains("钾")) { mean = 4.5; sd = 0.2; }
        else if (testItem.contains("ALT")) { mean = 35; sd = 8; }
        else if (testItem.contains("葡萄糖") || testItem.contains("GLU")) { mean = 5.0; sd = 0.4; }
        else { mean = 100; sd = 10; }

        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            double v = mean + (Math.random() - 0.5) * 2 * sd;
            // 注入两个失控点
            if (i == 5) v = mean + 3.5 * sd;
            if (i == 14) v = mean - 3.2 * sd;

            Map<String, Object> pt = new HashMap<>();
            pt.put("seq", i);
            pt.put("value", (double) Math.round(v * 100) / 100);
            pt.put("isOutOfControl", Math.abs(v - mean) > 3 * sd);
            points.add(pt);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("testItem", testItem);
        result.put("mean", mean);
        result.put("sd", sd);
        result.put("ucl", mean + 2 * sd);
        result.put("lcl", mean - 2 * sd);
        result.put("ucl3", mean + 3 * sd);
        result.put("lcl3", mean - 3 * sd);
        result.put("points", points);
        return result;
    }

    // ========== 内部 DTO ==========

    private static class TestItemTemplate {
        String item, unit, refRange;
        double mean, spread;
        TestItemTemplate(String item, String unit, String ref, double mean, double spread) {
            this.item = item; this.unit = unit; this.refRange = ref;
            this.mean = mean; this.spread = spread;
        }
    }
}
