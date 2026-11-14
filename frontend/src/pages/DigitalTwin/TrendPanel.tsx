// 趋势图面板：今日就诊趋势折线图 + 科室接诊量排行柱状图
import { BarChart, Bar, LineChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { TwinDeptRank, TwinTrendPoint } from '../../api/twin';

interface Props {
  trend: TwinTrendPoint[];
  deptRank: TwinDeptRank[];
}

export default function TrendPanel({ trend, deptRank }: Props) {
  return (
    <div style={{ display: 'flex', gap: 12, background: '#fff', padding: '8px 16px' }}>
      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ fontSize: 12, color: '#666', marginBottom: 4 }}>近 7 日就诊趋势</div>
        <ResponsiveContainer width="100%" height={90}>
          <LineChart data={trend}>
            <XAxis dataKey="date" fontSize={10} />
            <YAxis fontSize={10} allowDecimals={false} />
            <Tooltip />
            <Line type="monotone" dataKey="count" stroke="#1677ff" strokeWidth={2} dot={false} />
          </LineChart>
        </ResponsiveContainer>
      </div>
      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ fontSize: 12, color: '#666', marginBottom: 4 }}>今日科室接诊量排行</div>
        <ResponsiveContainer width="100%" height={90}>
          <BarChart data={deptRank} layout="vertical">
            <XAxis type="number" fontSize={10} allowDecimals={false} />
            <YAxis type="category" dataKey="deptName" fontSize={10} width={60} />
            <Tooltip />
            <Bar dataKey="count" fill="#13c2c2" radius={[0, 4, 4, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}
