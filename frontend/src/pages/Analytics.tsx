import {
  Alert,
  Card,
  Col,
  Progress,
  Row,
  Spin,
  Statistic,
  Table,
  Typography,
} from 'antd';
import { useEffect, useState } from 'react';
import { getAnalyticsOverview } from '../api/analytics';
import type { AnalyticsOverview } from '../api/types';

const { Text } = Typography;

/** 演示回退数据（后端未启动时页面可用） */
const mock: AnalyticsOverview = {
  trend: Array.from({ length: 14 }, (_, i) => ({
    date: new Date(Date.now() - (13 - i) * 86400000).toISOString().slice(5, 10),
    appointments: 260 + Math.round(Math.sin(i * 0.9) * 70) + i * 5,
    income: 78000 + Math.round(Math.sin(i * 0.9) * 18000) + i * 1500,
  })),
  deptOps: [
    { deptName: '心血管内科', appointments: 920, visits: 806, inHospital: 2 },
    { deptName: '消化内科', appointments: 745, visits: 660, inHospital: 0 },
    { deptName: '骨科', appointments: 610, visits: 548, inHospital: 0 },
    { deptName: '呼吸内科', appointments: 498, visits: 441, inHospital: 0 },
    { deptName: '儿科', appointments: 385, visits: 352, inHospital: 0 },
  ],
  drg: [
    { diagnosis: '高血压3级 极高危', caseCount: 12, avgDays: 8.4, totalCost: 68400 },
    { diagnosis: '急性阑尾炎', caseCount: 8, avgDays: 5.2, totalCost: 45600 },
    { diagnosis: '胆囊结石伴慢性胆囊炎（在院）', caseCount: 3, avgDays: 4.1, totalCost: 21200 },
  ],
};

export default function Analytics() {
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    getAnalyticsOverview()
      .then((d) => {
        setData(d);
        setLive(true);
      })
      .catch(() => {
        setData(mock);
        setLive(false);
      })
      .finally(() => setLoading(false));
  }, []);

  if (loading || !data) {
    return <div style={{ textAlign: 'center', padding: 64 }}><Spin size="large" /></div>;
  }

  const maxAppt = Math.max(1, ...data.trend.map((t) => t.appointments));
  const maxIncome = Math.max(1, ...data.trend.map((t) => t.income));
  const total30 = data.deptOps.reduce((s, d) => s + d.appointments, 0);
  const totalIncome14 = data.trend.reduce((s, t) => s + Number(t.income), 0);
  const avgAppt14 = Math.round(data.trend.reduce((s, t) => s + t.appointments, 0) / 14);

  const deptColumns = [
    { title: '科室', dataIndex: 'deptName' },
    { title: '近30天预约', dataIndex: 'appointments', sorter: (a: { appointments: number }, b: { appointments: number }) => a.appointments - b.appointments },
    { title: '已就诊', dataIndex: 'visits' },
    {
      title: '就诊率',
      render: (_: unknown, d: { appointments: number; visits: number }) =>
        `${d.appointments > 0 ? Math.round((d.visits / d.appointments) * 100) : 0}%`,
    },
    { title: '在院人数', dataIndex: 'inHospital' },
  ];

  const drgColumns = [
    { title: '分组诊断', dataIndex: 'diagnosis' },
    { title: '病例数', dataIndex: 'caseCount', sorter: (a: { caseCount: number }, b: { caseCount: number }) => a.caseCount - b.caseCount },
    { title: '平均住院日', dataIndex: 'avgDays', render: (v: number) => `${v} 天` },
    { title: '组内费用合计', dataIndex: 'totalCost', render: (v: number) => `¥${Number(v).toFixed(2)}` },
  ];

  return (
    <div>
      <h2 style={{ marginTop: 0 }}>
        运营决策分析
        <Text type="secondary" style={{ fontSize: 13, marginLeft: 12, fontWeight: 400 }}>
          趋势 / 科室运营 / DRG 简化分组
        </Text>
      </h2>
      {!live && (
        <Alert type="warning" showIcon message="后端未连接，展示演示数据；启动后端后自动加载实时统计。" style={{ marginBottom: 16 }} />
      )}

      <Row gutter={[16, 16]}>
        <Col xs={12} md={6}><Card size="small"><Statistic title="近14天日均门诊" value={avgAppt14} suffix="人次" /></Card></Col>
        <Col xs={12} md={6}><Card size="small"><Statistic title="近14天总收入" value={totalIncome14} precision={2} prefix="¥" /></Card></Col>
        <Col xs={12} md={6}><Card size="small"><Statistic title="近30天总预约" value={total30} suffix="人次" /></Card></Col>
        <Col xs={12} md={6}><Card size="small"><Statistic title="DRG 分组数" value={data.drg.length} suffix="组" /></Card></Col>
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col xs={24} lg={12}>
          <Card title="近 14 天门诊量趋势" size="small">
            {data.trend.map((t) => (
              <Row key={t.date} align="middle" gutter={8} style={{ marginBottom: 5 }}>
                <Col span={5}><Text type="secondary" style={{ fontSize: 12 }}>{t.date}</Text></Col>
                <Col span={14}><Progress percent={(t.appointments / maxAppt) * 100} showInfo={false} /></Col>
                <Col span={5}><Text style={{ fontSize: 12 }}>{t.appointments}</Text></Col>
              </Row>
            ))}
          </Card>
        </Col>
        <Col xs={24} lg={12}>
          <Card title="近 14 天收入趋势（实收）" size="small">
            {data.trend.map((t) => (
              <Row key={t.date} align="middle" gutter={8} style={{ marginBottom: 5 }}>
                <Col span={5}><Text type="secondary" style={{ fontSize: 12 }}>{t.date}</Text></Col>
                <Col span={14}><Progress percent={(Number(t.income) / maxIncome) * 100} showInfo={false} strokeColor="#fa8c16" /></Col>
                <Col span={5}><Text style={{ fontSize: 12 }}>¥{Number(t.income).toFixed(0)}</Text></Col>
              </Row>
            ))}
          </Card>
        </Col>
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col span={24}>
          <Card title="科室运营（近 30 天，按预约量排序）" size="small">
            <Table rowKey="deptName" size="small" columns={deptColumns} dataSource={data.deptOps} pagination={false} />
          </Card>
        </Col>
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col span={24}>
          <Card title="简化 DRG 住院分组" size="small">
            <Alert
              type="info"
              showIcon
              style={{ marginBottom: 12 }}
              message="简化口径：按出院诊断分组（未出院按入院诊断），费用按患者累计费用归集；正式 CHS-DRG 入组器与权重测算待后续版本接入。"
            />
            <Table rowKey="diagnosis" size="small" columns={drgColumns} dataSource={data.drg} pagination={false} />
          </Card>
        </Col>
      </Row>
    </div>
  );
}
