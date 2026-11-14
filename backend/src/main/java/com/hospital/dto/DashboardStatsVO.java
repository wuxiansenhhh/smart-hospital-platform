package com.hospital.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 数据驾驶舱统计 VO。
 */
@Data
public class DashboardStatsVO {

    /** 今日挂号数 */
    private long todayRegistrations;
    /** 今日已就诊数 */
    private long todayVisits;
    /** 今日处方数 */
    private long todayPrescriptions;
    /** 今日检查/检验数 */
    private long todayExams;
    /** 今日收入 */
    private BigDecimal todayIncome = BigDecimal.ZERO;
    /** 未缴费单据数（全院） */
    private long unpaidCount;
    /** 当前在院人数 */
    private long inHospitalCount;
    /** 急诊待诊人数 */
    private long emergencyWaiting;
    /** 进行中手术台次（含复苏） */
    private long ongoingSurgeries;
    /** 近效期药品批次（180 天内） */
    private long nearExpiryBatches;
    /** 科室门诊排行（今日，Top5） */
    private List<DeptRank> deptRank = new ArrayList<>();
    /** 近7日门诊趋势 */
    private List<TrendPoint> trend = new ArrayList<>();

    @Data
    public static class DeptRank {
        private String deptName;
        private long count;

        public DeptRank(String deptName, long count) {
            this.deptName = deptName;
            this.count = count;
        }
    }

    @Data
    public static class TrendPoint {
        private String date;
        private long count;

        public TrendPoint(String date, long count) {
            this.date = date;
            this.count = count;
        }
    }
}
