package com.hospital.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 运营分析 VO：14 天趋势 / 科室运营 / 简化 DRG 分组。
 */
@Data
public class AnalyticsVO {

    /** 近 14 天趋势 */
    private List<TrendRow> trend = new ArrayList<>();
    /** 科室运营（近 30 天） */
    private List<DeptOpsRow> deptOps = new ArrayList<>();
    /** 简化 DRG 分组（住院按出院诊断） */
    private List<DrgRow> drg = new ArrayList<>();

    @Data
    public static class TrendRow {
        private String date;
        /** 预约量 */
        private long appointments;
        /** 当日收入 */
        private BigDecimal income = BigDecimal.ZERO;

        public TrendRow(String date) {
            this.date = date;
        }
    }

    @Data
    public static class DeptOpsRow {
        private String deptName;
        /** 近 30 天预约量 */
        private long appointments;
        /** 近 30 天已就诊量 */
        private long visits;
        /** 当前在院人数 */
        private long inHospital;

        public DeptOpsRow(String deptName) {
            this.deptName = deptName;
        }
    }

    @Data
    public static class DrgRow {
        /** 分组诊断（出院诊断，未出院用入院诊断） */
        private String diagnosis;
        /** 病例数 */
        private int caseCount;
        /** 平均住院日 */
        private double avgDays;
        /** 组内总费用（按患者累计费用归集，简化口径） */
        private BigDecimal totalCost = BigDecimal.ZERO;
    }
}
