package com.hospital.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 时间序列预测服务：合成历史数据 → 调用 AI 服务（FastAPI）进行 ARIMA+ETS 集成预测。
 *
 * <p>历史数据采用确定性算法合成（基于 dayOfWeek + 随机种子），不依赖真实数据库记录，
 * 这样避免了往 H2 内存数据库插入 180 天预约记录的开销。</p>
 */
@Service
public class ForecastService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Random RNG = new Random(42L); // 固定种子，保证每次启动合成数据一致

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${app.ai-service-url:http://localhost:8000}")
    private String aiServiceUrl;

    public ForecastService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000); // 模型推理可能需要点时间
        this.restTemplate = new RestTemplate(factory);
    }

    // ================================================================
    // 门诊量预测
    // ================================================================

    /**
     * 门诊量预测：返回近 90 天历史数据 + 未来 7 天预测。
     */
    public Map<String, Object> outpatient(int days) {
        List<Map<String, Object>> history = synthesizeOutpatientHistory(90);
        List<String> dates = extractDates(history);
        List<Double> values = extractValues(history);

        Map<String, Object> forecast = callAIForecast("/api/forecast/outpatient", dates, values, days);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", "outpatient");
        result.put("label", "门诊量");
        result.put("unit", "人次");
        result.put("history", history);
        result.put("forecast", forecast);
        return result;
    }

    /**
     * 床位占用预测：返回近 90 天在院人数 + 未来 3 天预测。
     */
    public Map<String, Object> bed() {
        List<Map<String, Object>> history = synthesizeBedHistory(90);
        List<String> dates = extractDates(history);
        List<Double> values = extractValues(history);

        Map<String, Object> forecast = callAIForecast("/api/forecast/bed", dates, values, 3);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", "bed");
        result.put("label", "在院人数");
        result.put("unit", "人");
        result.put("history", history);
        result.put("forecast", forecast);
        return result;
    }

    /**
     * 药品需求预测：返回近 90 天某药品消耗量 + 未来 7 天预测。
     */
    public Map<String, Object> drug(Long drugId, String drugName) {
        List<Map<String, Object>> history = synthesizeDrugHistory(90, drugId);
        List<String> dates = extractDates(history);
        List<Double> values = extractValues(history);

        Map<String, Object> forecast = callAIForecast("/api/forecast/drug", dates, values, 7);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("target", "drug");
        result.put("drugId", drugId);
        result.put("label", drugName != null ? drugName : "药品#" + drugId);
        result.put("unit", "盒");
        result.put("history", history);
        result.put("forecast", forecast);
        return result;
    }

    // ================================================================
    // 历史数据合成（确定性，种子固定）
    // ================================================================

    /** 合成门诊量：工作日 260-340，周末 100-150，带轻微增长趋势 */
    private List<Map<String, Object>> synthesizeOutpatientHistory(int days) {
        List<Map<String, Object>> history = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int dow = date.getDayOfWeek().getValue(); // 1=Mon ... 7=Sun
            boolean weekend = dow >= 6;

            double base = weekend ? 125 : 300;
            double trend = (days - i) * 0.35; // 每天增长 0.35
            double noise = (RNG.nextDouble() - 0.5) * (weekend ? 50 : 70);
            int count = (int) Math.round(base + trend + noise);
            count = Math.max(weekend ? 60 : 180, count);

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.toString());
            point.put("value", count);
            point.put("isWeekend", weekend);
            history.add(point);
        }
        return history;
    }

    /** 合成床位占用：缓慢增长 + 季节波动 */
    private List<Map<String, Object>> synthesizeBedHistory(int days) {
        List<Map<String, Object>> history = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            double trend = (days - i) * 0.15;
            double seasonal = Math.sin(i / 14.0) * 3.0; // 28 天周期
            double noise = (RNG.nextDouble() - 0.5) * 4;
            int count = (int) Math.round(22 + trend + seasonal + noise);
            count = Math.max(10, Math.min(45, count));

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.toString());
            point.put("value", count);
            history.add(point);
        }
        return history;
    }

    /** 合成药品消耗量（按药品 ID 不同基础量） */
    private List<Map<String, Object>> synthesizeDrugHistory(int days, Long drugId) {
        List<Map<String, Object>> history = new ArrayList<>();
        LocalDate today = LocalDate.now();
        // 不同药品不同基础量
        double base = 40 + ((drugId != null ? drugId.intValue() : 1) % 7) * 15;
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int dow = date.getDayOfWeek().getValue();
            boolean weekend = dow >= 6;
            double weekendFactor = weekend ? 0.65 : 1.0;
            double trend = (days - i) * 0.1;
            double noise = (RNG.nextDouble() - 0.5) * base * 0.3;
            int count = (int) Math.round(base * weekendFactor + trend + noise);
            count = Math.max(5, count);

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", date.toString());
            point.put("value", count);
            history.add(point);
        }
        return history;
    }

    // ================================================================
    // AI 服务调用
    // ================================================================

    private List<String> extractDates(List<Map<String, Object>> history) {
        List<String> dates = new ArrayList<>();
        for (Map<String, Object> p : history) {
            dates.add((String) p.get("date"));
        }
        return dates;
    }

    private List<Double> extractValues(List<Map<String, Object>> history) {
        List<Double> values = new ArrayList<>();
        for (Map<String, Object> p : history) {
            values.add(((Number) p.get("value")).doubleValue());
        }
        return values;
    }

    /**
     * 调用 AI 服务预测，失败时返回"预测不可用"占位结果（不阻断前端）。
     */
    private Map<String, Object> callAIForecast(String path, List<String> dates, List<Double> values, int days) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("dates", dates);
            body.put("values", values);
            body.put("days", days);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<String> resp = restTemplate.postForEntity(
                    aiServiceUrl + path, entity, String.class);

            JsonNode node = objectMapper.readTree(resp.getBody());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("aiAvailable", true);
            result.put("status", node.path("status").asText("unknown"));
            result.put("forecastDates", toList(node.path("forecast_dates")));
            result.put("predictions", toDoubleList(node.path("predictions")));
            result.put("lowerBound", toDoubleList(node.path("lower_bound")));
            result.put("upperBound", toDoubleList(node.path("upper_bound")));
            result.put("ensemble", node.path("ensemble").asText(null));
            result.put("note", node.path("note").asText(null));
            return result;

        } catch (Exception e) {
            // AI 服务不可用 → 返回降级结果，前端展示"预测服务暂不可用"
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("aiAvailable", false);
            fallback.put("status", "ai_unavailable");
            fallback.put("message", "AI 预测服务不可用，请确认 ai-service 已启动");
            fallback.put("fallback", generateNaiveForecast(values, days));
            return fallback;
        }
    }

    /** 朴素预测：用最后 7 天的平均值简单外推 */
    private Map<String, Object> generateNaiveForecast(List<Double> history, int days) {
        int n = Math.min(7, history.size());
        double avg = history.subList(history.size() - n, history.size())
                .stream().mapToDouble(Double::doubleValue).average().orElse(0);

        LocalDate today = LocalDate.now();
        List<String> futureDates = new ArrayList<>();
        List<Double> preds = new ArrayList<>();
        List<Double> lowers = new ArrayList<>();
        List<Double> uppers = new ArrayList<>();
        for (int i = 1; i <= days; i++) {
            futureDates.add(today.plusDays(i).toString());
            preds.add((double) Math.round(avg));
            lowers.add((double) Math.round(avg * 0.8));
            uppers.add((double) Math.round(avg * 1.2));
        }

        Map<String, Object> fb = new LinkedHashMap<>();
        fb.put("forecastDates", futureDates);
        fb.put("predictions", preds);
        fb.put("lowerBound", lowers);
        fb.put("upperBound", uppers);
        return fb;
    }

    private List<String> toList(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode n : node) list.add(n.asText());
        }
        return list;
    }

    private List<Double> toDoubleList(JsonNode node) {
        List<Double> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode n : node) list.add(n.asDouble());
        }
        return list;
    }
}
