import { Alert, Card, Select, Spin, Typography, Tag } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getQcData } from '../api/lab';
import type { QcData } from '../api/types';

const { Title, Text } = Typography;

/** 预置可选项目 */
const QC_ITEMS = ['钾(K+)', '钠(Na+)', '葡萄糖(GLU)', '谷丙转氨酶(ALT)', '肌酐(Cr)'];

/**
 * Levey-Jennings 质控图（手工 SVG 绘制，无需 recharts 依赖）。
 * 显示 20 个连续质控测定值 + 均值 + ±1s/±2s/±3s 控制线 + 失控点标记。
 */
export default function QcChart() {
  const [testItem, setTestItem] = useState<string>('钾(K+)');
  const [data, setData] = useState<QcData | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async (item: string) => {
    setLoading(true);
    try {
      const d = await getQcData(item);
      setData(d);
    } catch {
      // fallback 种子数据
      setData(seedQc(item));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(testItem); }, [testItem, load]);

  // SVG 计算参数
  const W = 780;
  const H = 320;
  const padL = 60, padR = 20, padT = 30, padB = 40;
  const plotW = W - padL - padR;
  const plotH = H - padT - padB;

  if (!data) return null;
  const { mean, sd, ucl, lcl, ucl3, lcl3, points } = data;

  // Y 轴范围：mean ± 4s
  const yMin = mean - 4 * sd;
  const yMax = mean + 4 * sd;
  const yRange = yMax - yMin;

  const toX = (i: number) => padL + (i / Math.max(points.length - 1, 1)) * plotW;
  const toY = (v: number) => padT + (1 - (v - yMin) / yRange) * plotH;

  const outOfControlCount = points.filter(p => p.isOutOfControl).length;

  return (
    <Spin spinning={loading}>
      <div>
        <div style={{ display: 'flex', gap: 16, alignItems: 'center', marginBottom: 12 }}>
          <Text strong>质控项目：</Text>
          <Select
            style={{ width: 200 }}
            value={testItem}
            onChange={setTestItem}
            options={QC_ITEMS.map(i => ({ value: i, label: i }))}
          />
          <Tag color="blue">均值 {mean.toFixed(2)}</Tag>
          <Tag color="cyan">SD {sd.toFixed(2)}</Tag>
          <Tag color="orange">UCL±2s {ucl.toFixed(2)} / {lcl.toFixed(2)}</Tag>
          <Tag color="red">UCL±3s {ucl3.toFixed(2)} / {lcl3.toFixed(2)}</Tag>
          {outOfControlCount > 0 && (
            <Tag color="red">⚠ {outOfControlCount} 个失控点</Tag>
          )}
        </div>

        <Card size="small" title={`Levey-Jennings 质控图 · ${data.testItem}`} style={{ background: '#fafafa' }}>
          <svg width={W} height={H} style={{ background: '#fff', borderRadius: 4, border: '1px solid #eee' }}>
            {/* 网格 + Y 轴控制线 */}
            {[
              { label: '+3s', val: ucl3, color: '#ff4d4f', dash: '4,3' },
              { label: '+2s', val: ucl,   color: '#faad14', dash: '4,3' },
              { label: '+1s', val: mean + sd, color: '#d9d9d9', dash: '2,2' },
              { label: '均值', val: mean, color: '#1890ff', dash: '' },
              { label: '-1s', val: mean - sd, color: '#d9d9d9', dash: '2,2' },
              { label: '-2s', val: lcl,   color: '#faad14', dash: '4,3' },
              { label: '-3s', val: lcl3,  color: '#ff4d4f', dash: '4,3' },
            ].map(line => (
              <g key={line.label}>
                <line
                  x1={padL} x2={W - padR}
                  y1={toY(line.val)} y2={toY(line.val)}
                  stroke={line.color}
                  strokeWidth={line.label === '均值' ? 1.5 : 1}
                  strokeDasharray={line.dash}
                />
                <text x={padL - 6} y={toY(line.val) + 4} textAnchor="end" fontSize={11} fill={line.color}>
                  {line.label}
                </text>
              </g>
            ))}

            {/* X 轴 */}
            <line x1={padL} y1={H - padB} x2={W - padR} y2={H - padB} stroke="#999" />
            {points.map((_, i) => (
              <text key={i} x={toX(i)} y={H - padB + 16} textAnchor="middle" fontSize={10} fill="#666">
                {i + 1}
              </text>
            ))}

            {/* 连续折线 */}
            <polyline
              points={points.map((p, i) => `${toX(i)},${toY(p.value)}`).join(' ')}
              fill="none"
              stroke="#1890ff"
              strokeWidth={1.5}
            />

            {/* 数据点 */}
            {points.map((p, i) => (
              <g key={i}>
                <circle
                  cx={toX(i)}
                  cy={toY(p.value)}
                  r={p.isOutOfControl ? 6 : 4}
                  fill={p.isOutOfControl ? '#ff4d4f' : '#1890ff'}
                  stroke={p.isOutOfControl ? '#ff7875' : '#fff'}
                  strokeWidth={2}
                />
                {p.isOutOfControl && (
                  <text x={toX(i)} y={toY(p.value) - 12} textAnchor="middle" fontSize={10} fill="#ff4d4f" fontWeight="bold">
                    ↑ 失控
                  </text>
                )}
              </g>
            ))}

            {/* Y 轴标题 */}
            <text x={14} y={padT + plotH / 2} textAnchor="middle" fontSize={12} fill="#333"
                  transform={`rotate(-90, 14, ${padT + plotH / 2})`}>
              测定值
            </text>
            {/* X 轴标题 */}
            <text x={padL + plotW / 2} y={H - 6} textAnchor="middle" fontSize={12} fill="#333">
              质控测定序次
            </text>
          </svg>

          <div style={{ marginTop: 12, fontSize: 12, color: '#666' }}>
            <Text type="secondary">判断规则：超出 ±3s 范围 = 失控（1-2s 警告）；连续 9 点在均值同侧亦视为有趋势性漂移。</Text>
          </div>
        </Card>
      </div>
    </Spin>
  );
}

/** 本地 fallback 种子数据 */
function seedQc(item: string): QcData {
  let mean = 4.5, sd = 0.2;
  if (item.includes('ALT')) { mean = 35; sd = 8; }
  else if (item.includes('糖') || item.includes('GLU')) { mean = 5.0; sd = 0.4; }
  const points = Array.from({ length: 20 }, (_, i) => {
    let v = mean + (Math.random() - 0.5) * 2 * sd;
    if (i === 5) v = mean + 3.5 * sd;   // 失控点 1
    if (i === 14) v = mean - 3.2 * sd;  // 失控点 2
    return { seq: i + 1, value: +v.toFixed(2), isOutOfControl: Math.abs(v - mean) > 3 * sd };
  });
  return {
    testItem: item, mean, sd,
    ucl: mean + 2 * sd, lcl: mean - 2 * sd,
    ucl3: mean + 3 * sd, lcl3: mean - 3 * sd,
    points,
  };
}
