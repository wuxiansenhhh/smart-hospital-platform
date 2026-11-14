package com.hospital.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hospital.domain.ExamRequest;
import com.hospital.domain.PacsImage;
import com.hospital.domain.enums.ExamStatus;
import com.hospital.domain.enums.ExamType;
import com.hospital.repository.ExamRequestRepository;
import com.hospital.repository.PacsImageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * PACS 影像服务：伪 DICOM 生成 / 影像上传 / 报告模板。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PacsService {

    private final PacsImageRepository pacsImageRepository;
    private final ExamRequestRepository examRequestRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Random RND = new Random();

    /** 报告模板库（4 种常见影像类型） */
    public List<Map<String, Object>> getReportTemplates() {
        List<Map<String, Object>> templates = new ArrayList<>();

        templates.add(tpl("胸部CT平扫", "CT", Arrays.asList(
                tplFinding("双肺纹理清晰，各叶支气管通畅，肺实质未见明显异常密度影"),
                tplFinding("纵隔居中，气管及主支气管通畅，纵隔内未见明显肿大淋巴结"),
                tplFinding("双侧胸膜未见明显增厚，双侧胸腔未见明显积液"),
                tplFinding("心脏各房室大小正常，主动脉壁未见明显钙化")
        ), "胸部CT平扫未见明显异常。建议定期体检复查。"));

        templates.add(tpl("腹部B超", "US", Arrays.asList(
                tplFinding("肝：大小形态正常，包膜光滑，实质回声均匀，肝内管道结构清晰"),
                tplFinding("胆：大小正常，壁光滑，腔内透声好，未见明显结石及占位"),
                tplFinding("胰：大小形态正常，实质回声均匀，主胰管未见扩张"),
                tplFinding("脾：大小正常，实质回声均匀"),
                tplFinding("双肾：大小形态正常，包膜光滑，实质回声均匀，集合系统未见分离")
        ), "腹部各脏器未见明显异常声像图。"));

        templates.add(tpl("胸部DR", "DR", Arrays.asList(
                tplFinding("胸廓对称，双肺纹理清晰，各叶支气管通畅"),
                tplFinding("双肺门影不大，结构清晰"),
                tplFinding("心影大小正常，心胸比约0.45"),
                tplFinding("主动脉弓及降主动脉走行自然，未见明显增宽"),
                tplFinding("双侧肋膈角锐利，膈面光滑")
        ), "胸部DR未见明显异常。"));

        templates.add(tpl("头颅MRI", "MR", Arrays.asList(
                tplFinding("脑实质内未见明显异常信号影，灰白质分界清晰"),
                tplFinding("脑室系统大小形态正常，脑沟脑回未见明显变浅或增宽"),
                tplFinding("中线结构居中，脑干及小脑形态正常"),
                tplFinding("颅内未见明显占位性病变及出血征象")
        ), "头颅MRI平扫未见明显异常。"));

        return templates;
    }

    private Map<String, Object> tpl(String name, String modality, List<Map<String, String>> findings, String impression) {
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("name", name);
        m.put("modality", modality);
        m.put("findings", findings);
        m.put("impression", impression);
        m.put("techNote", "检查顺利完成，图像质量良好，满足诊断要求。");
        return m;
    }

    private Map<String, String> tplFinding(String text) {
        Map<String, String> m = new java.util.HashMap<>();
        m.put("text", text);
        m.put("severity", "normal"); // normal / mild / moderate / severe
        return m;
    }

    /** 为 PACS 申请生成/上传影像（伪 DICOM） */
    @Transactional
    public List<PacsImage> uploadImages(Long requestId, int count) {
        Optional<ExamRequest> opt = examRequestRepository.findById(requestId);
        if (!opt.isPresent()) {
            throw new RuntimeException("申请单不存在");
        }
        ExamRequest req = opt.get();
        if (req.getExamType() != ExamType.PACS) {
            throw new RuntimeException("仅 PACS 类型申请可上传影像");
        }

        // 已存在的先清掉（重新生成）
        List<PacsImage> existing = pacsImageRepository.findByRequestIdOrderByInstanceNoAsc(requestId);
        pacsImageRepository.deleteAll(existing);

        String modality = req.getModality() != null ? req.getModality() : "CT";
        String bodyPart = req.getBodyPart() != null ? req.getBodyPart() : "CHEST";

        List<PacsImage> saved = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            PacsImage img = new PacsImage();
            img.setRequestId(requestId);
            img.setPatientId(req.getPatientId());
            img.setInstanceNo(i + 1);
            img.setSopUid("1.2.840.10003.1." + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
            img.setWindowCenter(modality.equals("DR") ? 128 : 40);
            img.setWindowWidth(modality.equals("DR") ? 256 : 400);

            // 生成伪 DICOM
            BufferedImage full = generatePseudoImage(modality, bodyPart, 512, 512, i, count);
            img.setImageBase64(encodePng(full));
            img.setFileSize((long) (full.getWidth() * full.getHeight() * 1.5));
            img.setWidth(full.getWidth());
            img.setHeight(full.getHeight());

            // 生成缩略图
            BufferedImage thumb = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
            Graphics2D tg = thumb.createGraphics();
            tg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            tg.drawImage(full, 0, 0, 128, 128, null);
            tg.dispose();
            img.setThumbBase64(encodePng(thumb));

            saved.add(pacsImageRepository.save(img));
        }

        // 更新申请单状态
        req.setStatus(ExamStatus.IN_PROGRESS);
        examRequestRepository.save(req);

        log.info("为申请 {} 生成 {} 张伪影像", requestId, count);
        return saved;
    }

    /** 列出申请单所有影像 */
    public List<PacsImage> listByRequest(Long requestId) {
        return pacsImageRepository.findByRequestIdOrderByInstanceNoAsc(requestId);
    }

    /** 列出待出报告的 PACS 申请 */
    public List<ExamRequest> listUnreportedPacs() {
        List<ExamRequest> all = examRequestRepository.findAll();
        List<ExamRequest> result = new ArrayList<>();
        for (ExamRequest r : all) {
            if (r.getExamType() == ExamType.PACS
                    && (r.getStatus() == ExamStatus.ORDERED || r.getStatus() == ExamStatus.IN_PROGRESS)) {
                result.add(r);
            }
        }
        return result;
    }

    /** 保存结构化报告 */
    @Transactional
    public ExamRequest saveStructuredReport(Long requestId, String findings, String impression, String techNote) {
        Optional<ExamRequest> opt = examRequestRepository.findById(requestId);
        if (!opt.isPresent()) throw new RuntimeException("申请单不存在");
        ExamRequest req = opt.get();

        try {
            java.util.Map<String, String> report = new java.util.HashMap<>();
            report.put("findings", findings != null ? findings : "");
            report.put("impression", impression != null ? impression : "");
            report.put("techNote", techNote != null ? techNote : "");
            req.setStructuredReport(objectMapper.writeValueAsString(report));
        } catch (Exception e) {
            log.warn("结构化报告 JSON 序列化失败: {}", e.getMessage());
        }

        req.setReportText(findings);
        req.setReportConclusion(impression);
        req.setStatus(ExamStatus.REPORTED);
        return examRequestRepository.save(req);
    }

    // ---- 伪 DICOM 生成（Graphics2D 画不同 modality 风格） ----

    private BufferedImage generatePseudoImage(String modality, String bodyPart, int w, int h, int slice, int total) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 背景：DR 是白的（X光负片），CT/MR/US 是黑底
        if ("DR".equals(modality)) {
            g.setColor(Color.WHITE);
        } else {
            g.setColor(Color.BLACK);
        }
        g.fillRect(0, 0, w, h);

        switch (modality) {
            case "CT":
                drawCt(img, g, w, h, slice, total);
                break;
            case "MR":
                drawMr(img, g, w, h, slice, total);
                break;
            case "DR":
                drawDr(img, g, w, h, bodyPart);
                break;
            case "US":
                drawUs(img, g, w, h);
                break;
            default:
                drawCt(img, g, w, h, slice, total);
        }

        // 叠加边框和信息
        drawOverlay(g, w, h, modality, bodyPart, slice, total);
        g.dispose();
        return img;
    }

    private void drawCt(BufferedImage img, Graphics2D g, int w, int h, int slice, int total) {
        // CT 是圆形 FOV + 灰度，模拟肺部/腹部横断面
        int cx = w / 2, cy = h / 2;
        int r = Math.min(w, h) / 2 - 30;

        // 灰度 FOV 圆
        float baseGray = 0.3f + 0.01f * slice;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = Math.hypot(x - cx, y - cy);
                if (d < r) {
                    int gv = (int) ((baseGray + Math.sin(d * 0.05 + slice * 0.3) * 0.1) * 255);
                    gv = Math.max(0, Math.min(255, gv));
                    img.setRGB(x, y, new Color(gv, gv, gv).getRGB());
                }
            }
        }

        // 肺部：两个黑洞样区域（空气=黑）
        if ("CHEST".equalsIgnoreCase("CHEST")) {
            g.setColor(Color.BLACK);
            g.fillOval(cx - r / 2 - 20, cy - 30, 80, 100);
            g.fillOval(cx + r / 2 - 60, cy - 30, 80, 100);
            // 亮点：模拟结节（随机在某几个 slice）
            if (slice == total / 2 || slice == total / 2 + 1) {
                g.setColor(Color.LIGHT_GRAY);
                g.fillOval(cx - r / 2 - 5, cy + 10, 8, 8);
            }
        }

        // 骨骼（边缘高亮）
        g.setColor(new Color(220, 220, 220));
        g.drawOval(cx - r, cy - r, r * 2, r * 2);
    }

    private void drawMr(BufferedImage img, Graphics2D g, int w, int h, int slice, int total) {
        // MR 头部：白底 + T1/T2 对比
        int cx = w / 2, cy = h / 2;
        int r = Math.min(w, h) / 2 - 40;

        // 脑组织（浅灰）
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = Math.hypot(x - cx, y - cy);
                if (d < r) {
                    int gv = 180 + (int) (Math.sin(d * 0.03 + slice * 0.5) * 40);
                    gv = Math.max(100, Math.min(255, gv));
                    img.setRGB(x, y, new Color(gv, gv, gv - 10).getRGB());
                }
            }
        }
        // 脑室（暗区）
        g.setColor(new Color(80, 80, 120));
        g.fillOval(cx - 25, cy - 20, 50, 70);
        // 颅骨边缘
        g.setColor(new Color(230, 230, 240));
        g.drawOval(cx - r, cy - r, r * 2, r * 2);
    }

    private void drawDr(BufferedImage img, Graphics2D g, int w, int h, String bodyPart) {
        // X 光：白色背景 + 暗色骨骼/软组织
        if ("CHEST".equalsIgnoreCase(bodyPart)) {
            // 锁骨
            g.setColor(new Color(100, 100, 100));
            g.drawLine(80, 140, w / 2, 170);
            g.drawLine(w - 80, 140, w / 2, 170);
            // 肋骨
            for (int i = 0; i < 10; i++) {
                int y = 160 + i * 25;
                g.drawArc(60, y - 20, 180, 50, 200, 140);
                g.drawArc(w - 240, y - 20, 180, 50, 200, 140);
            }
            // 心脏影（左中下部暗色）
            g.setColor(new Color(130, 130, 130));
            g.fillOval(w / 2 - 20, h / 2 + 20, 90, 120);
            // 肺野透明度
            for (int y = 180; y < h - 40; y++) {
                for (int x = 80; x < w - 80; x++) {
                    int gray = 230 + RND.nextInt(20);
                    img.setRGB(x, y, new Color(gray, gray, gray).getRGB());
                }
            }
        } else {
            // 通用：脊柱
            g.setColor(new Color(90, 90, 90));
            for (int i = 0; i < 6; i++) {
                g.drawRect(w / 2 - 15, 100 + i * 50, 30, 40);
            }
        }
    }

    private void drawUs(BufferedImage img, Graphics2D g, int w, int h) {
        // 超声：灰度扇形 + 散斑噪声
        int cx = w / 2, cy = h - 20;
        // 扇形
        g.setColor(new Color(40, 40, 40));
        g.fillArc(20, 20, w - 40, h - 40, 200, 140);
        // 散斑（白色小点模拟超声波）
        for (int i = 0; i < 1500; i++) {
            int px = RND.nextInt(w);
            int py = RND.nextInt(h);
            double d = Math.hypot(px - cx, py - cy);
            if (d < h - 40) {
                int br = 150 + RND.nextInt(80);
                img.setRGB(px, py, new Color(br, br, br).getRGB());
            }
        }
        // 囊肿（圆形暗区）
        g.setColor(new Color(20, 20, 20));
        g.fillOval(cx + 30, cy - 180, 40, 40);
        g.setColor(new Color(200, 200, 200));
        g.drawOval(cx + 30, cy - 180, 40, 40);
    }

    private void drawOverlay(Graphics2D g, int w, int h, String modality, String bodyPart, int slice, int total) {
        // 黑色边框 + 左上信息
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, w, 28);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Monospaced", Font.PLAIN, 12));
        g.drawString("MODALITY: " + modality, 8, 18);
        g.drawString("BODY: " + bodyPart, 130, 18);
        g.drawString("SLICE: " + (slice + 1) + "/" + total, w - 100, 18);

        // 右下像素标记
        g.setColor(new Color(255, 100, 100));
        g.fillRect(w - 20, h - 20, 12, 12);
    }

    private String encodePng(BufferedImage img) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            byte[] bytes = baos.toByteArray();
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
        } catch (Exception e) {
            log.error("PNG 编码失败", e);
            return "";
        }
    }
}
