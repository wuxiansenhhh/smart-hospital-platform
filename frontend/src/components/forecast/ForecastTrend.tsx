import React from 'react';
import {
  ComposedChart,
  Line,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
  Legend,
  ReferenceLine,
} from 'recharts';
import { Alert, Card, Table, Tag, Typography, Space } from 'antd';
import { WarningOutlined, RobotOutlined, ThunderboltOutlined } from '@ant-design/icons';
import type { ForecastResponse } from '../../api/forecast';

const { Text } = Typography;

interface ForecastTrendProps {
  data: ForecastResponse;
  loading?: boolean;
  height?: number;
}

/**
 * 预测趋势图组件：历史数据实线蓝色 + 预测数据虚线橙色 + 置信区间浅色阴影。
 *
 * <p>使用 Recharts 的 ComposedChart 组合 Line（历史+预测） + Area（置信区间）。</p>
 */
export const ForecastTrend: React.FC<ForecastTrendProps> = ({ data, loading, height = 320 }) => {
  if (!data) return null;

  const { history, forecast, label, unit } = data;
  const aiResult = forecast;

  // 获取实际预测数据（AI 正常 or fallback 兜底）
  const hasForecast = aiResult?.aiAvailable || aiResult?.fallback;
  const useFallback = !aiResult?.aiAvailable && !!aiResult?.fallback;
  const fDates = aiResult?.aiAvailable
    ? aiResult.forecastDates ?? []
    : aiResult?.fallback?.forecastDates ?? [];
  const fPreds = aiResult?.aiAvailable
    ? aiResult.predictions ?? []
    : aiResult?.fallback?.predictions ?? [];
  const fLowers = aiResult?.aiAvailable
    ? aiResult.lowerBound ?? []
    : aiResult?.fallback?.lowerBound ?? [];
  const fUppers = aiResult?.aiAvailable
    ? aiResult.upperBound ?? []
    : aiResult?.fallback?.upperBound ?? [];

  // 构建 Recharts 数据：历史 + 预测拼接
  // 约定：历史数据用 actual 字段，预测用 predicted/lo/hi 字段
  const chartData = history.map((p) => ({
    date: p.date.slice(5), // MM-DD
    actual: p.value,
    actualFull: p.date,
    isForecast: false,
    isWeekend: p.isWeekend,
  }));

  // 预测数据接到 history 后面（用 NaN 让 actual 线自然中断）
  // 但 Recharts Line 需要连续点，所以我们改用：历史最后一个点复制到预测第一个点，实现"衔接"
  if (chartData.length > 0 && hasForecast) {
    // 衔接点：把 history 最后一天也标记为预测起始，画一条垂直线分隔
    const last = chartData[chartData.length - 1];
    // 在实际业务中应该是预测从"明天"开始
    // 但为了图表连续，我们加一个衔接点：历史最后一天的 actual + 第一天预测的 predicted 都有值
  }

  // 为了简洁：分开画两条线
  // 历史线（蓝色实线）：只画 history 的 actual
  // 预测线（橙色虚线）：从 history 最后一天的值开始 → 接 forecast
  const forecastLineData: any[] = [];
  if (hasForecast && chartData.length > 0) {
    // 衔接点
    const last = chartData[chartData.length - 1];
    forecastLineData.push({
      date: last.date,
      predicted: last.actual,
      lo: last.actual,
      hi: last.actual,
    });
    for (let i = 0; i < fDates.length; i++) {
      forecastLineData.push({
        date: fDates[i].slice(5),
        predicted: fPreds[i],
        lo: fLowers[i],
        hi: fUppers[i],
      });
    }
  }

  // 合并成一个数据集（同一天 key 会合并）
  const merged = chartData.map((h) => ({ ...h }));
  for (const f of forecastLineData) {
    // 找相同 date 合并
    const existing = merged.find((m) => m.date === f.date);
    if (existing) {
      Object.assign(existing, f);
    } else {
      merged.push({ ...f });
    }
  }

  // 找出 history 最后一天在 merged 里的索引 → 画 ReferenceLine 分隔
  const historyLastIdx = chartData.length - 1;

  // 表格数据
  const tableDataSource = fDates.map((d, i) => ({
    key: d,
    date: d,
    predicted: Math.round(fPreds[i]),
    lower: Math.round(fLowers[i]),
    upper: Math.round(fUppers[i]),
  }));

  return (
    <div>
      {/* 图表 */}
      <div style={{ width: '100%', height }}>
        <ResponsiveContainer width="100%" height="100%">
          <ComposedChart data={merged} margin={{ top: 8, right: 16, left: 0, bottom: 0 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" />
            <XAxis dataKey="date" tick={{ fontSize: 11 }} interval="preserveStartEnd" />
            <YAxis
              tick={{ fontSize: 11 }}
              label={{ value: unit, angle: -90, position: 'insideLeft', style: { fontSize: 11 } }}
            />
            <Tooltip
              contentStyle={{ fontSize: 12 }}
              formatter={(value: any, name: any) => {
                if (value === undefined || value === null) return ['', ''];
                const names: Record<string, string> = {
                  actual: '历史实际',
                  predicted: 'AI 预测',
                  lo: '下限',
                  hi: '上限',
                };
                return [typeof value === 'number' ? value.toFixed(0) : value, names[name] ?? name];
              }}
            />
            <Legend wrapperStyle={{ fontSize: 12 }} />

            {/* 置信区间（浅色阴影）—— 只在预测区域有值 */}
            <Area
              type="monotone"
              dataKey="hi"
              stroke="none"
              fill="rgba(250, 173, 20, 0.15)"
              name="上限"
              isAnimationActive={false}
            />
            <Area
              type="monotone"
              dataKey="lo"
              stroke="none"
              fill="#fff"
              fillOpacity={1}
              name="下限"
              isAnimationActive={false}
            />

            {/* 历史数据（蓝色实线） */}
            <Line
              type="monotone"
              dataKey="actual"
              stroke="#1890FF"
              strokeWidth={2}
              dot={false}
              name="历史实际"
              isAnimationActive={false}
            />

            {/* 预测数据（橙色虚线） */}
            {hasForecast && (
              <Line
                type="monotone"
                dataKey="predicted"
                stroke="#FAAD14"
                strokeWidth={2}
                strokeDasharray="5 3"
                dot={{ r: 3, fill: '#FAAD14' }}
                name={useFallback ? '朴素预测' : 'AI 预测'}
                isAnimationActive={false}
              />
            )}

            {/* 分隔线：历史 | 预测 */}
            {historyLastIdx >= 0 && (
              <ReferenceLine
                x={merged[historyLastIdx]?.date}
                stroke="#faad14"
                strokeDasharray="3 3"
                label={{ value: '预测起点', fill: '#faad14', fontSize: 10, position: 'top' }}
              />
            )}
          </ComposedChart>
        </ResponsiveContainer>
      </div>

      {/* 状态提示 + 数据表格 */}
      <div style={{ marginTop: 12 }}>
        <Space size="middle" style={{ marginBottom: 8 }}>
          <Text strong>{label}预测</Text>
          {aiResult?.aiAvailable && (
            <Tag color="green" icon={<RobotOutlined />}>
              ARIMA+ETS 集成 · 真实 AI
            </Tag>
          )}
          {useFallback && (
            <Tag color="orange" icon={<WarningOutlined />}>
              AI 服务未启动 · 朴素预测兜底
            </Tag>
          )}
          {aiResult?.ensemble && <Text type="secondary">集成策略：{aiResult.ensemble}</Text>}
        </Space>

        {hasForecast && (
          <Table
            size="small"
            pagination={false}
            dataSource={tableDataSource}
            rowKey="date"
            columns={[
              { title: '日期', dataIndex: 'date', width: 100 },
              {
                title: '预测值',
                dataIndex: 'predicted',
                width: 100,
                render: (v: number) => (
                  <span style={{ color: '#FAAD14', fontWeight: 'bold' }}>{v} {unit}</span>
                ),
              },
              { title: '下限', dataIndex: 'lower', width: 80 },
              { title: '上限', dataIndex: 'upper', width: 80 },
            ]}
          />
        )}

        {!hasForecast && (
          <Alert
            type="warning"
            showIcon
            icon={<ThunderboltOutlined />}
            message="AI 预测服务暂不可用"
            description={aiResult?.message ?? '请确认 ai-service (FastAPI) 已启动后刷新'}
          />
        )}
      </div>
    </div>
  );
};

export default ForecastTrend;
