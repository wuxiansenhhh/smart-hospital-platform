// KPI 看板（数据驱动，5 指标）
import {
  ClockCircleOutlined,
  FileSearchOutlined,
  HeartOutlined,
  MedicineBoxOutlined,
  TeamOutlined,
} from '@ant-design/icons';
import { Card, Col, Row, Statistic } from 'antd';
import type { TwinKpi } from '../../api/twin';

export default function KpiDashboard({ kpi }: { kpi: TwinKpi | null }) {
  const reg = kpi?.todayRegistrations ?? 0;
  const waiting = kpi?.waitingCount ?? 0;
  const visiting = kpi?.visitingCount ?? 0;
  const exams = kpi?.todayExams ?? 0;
  const occupancy = kpi?.emergencyOccupancy ?? 0;

  return (
    <Row gutter={[8, 0]} wrap={false}>
      <Col flex="1 1 0">
        <Card size="small" styles={{ body: { padding: '8px 12px' } }}>
          <Statistic title="今日挂号" value={reg} prefix={<MedicineBoxOutlined />} />
        </Card>
      </Col>
      <Col flex="1 1 0">
        <Card size="small" styles={{ body: { padding: '8px 12px' } }}>
          <Statistic
            title="候诊人数"
            value={waiting}
            prefix={<ClockCircleOutlined />}
            valueStyle={{ color: waiting > 15 ? '#fa8c16' : undefined }}
          />
        </Card>
      </Col>
      <Col flex="1 1 0">
        <Card size="small" styles={{ body: { padding: '8px 12px' } }}>
          <Statistic title="就诊人数" value={visiting} prefix={<TeamOutlined />} valueStyle={{ color: '#1677ff' }} />
        </Card>
      </Col>
      <Col flex="1 1 0">
        <Card size="small" styles={{ body: { padding: '8px 12px' } }}>
          <Statistic title="今日检查" value={exams} prefix={<FileSearchOutlined />} />
        </Card>
      </Col>
      <Col flex="1 1 0">
        <Card size="small" styles={{ body: { padding: '8px 12px' } }}>
          <Statistic
            title="急诊占用率"
            value={occupancy}
            suffix="%"
            prefix={<HeartOutlined />}
            valueStyle={{ color: occupancy > 85 ? '#cf1322' : '#1677ff' }}
          />
        </Card>
      </Col>
    </Row>
  );
}
