import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Button,
  Card,
  Col,
  Descriptions,
  Input,
  List,
  message,
  Row,
  Space,
  Spin,
  Table,
  Tag,
  Timeline,
  Typography,
} from 'antd';
import { FileTextOutlined, SearchOutlined } from '@ant-design/icons';
import { api } from '../api/client';
import { mockAppointments, mockEmrRecords, mockVisits } from '../api/mock';
import type { Appointment, MedicalRecord, Patient, Visit } from '../api/types';

const { Title, Paragraph, Text } = Typography;

const slotText = (s: string) => (s === 'MORNING' ? '上午' : '下午');
const statusColor: Record<string, string> = {
  BOOKED: 'blue',
  VISITED: 'green',
  CANCELLED: 'default',
  NOSHOW: 'red',
};
const statusText: Record<string, string> = {
  BOOKED: '已预约',
  VISITED: '已就诊',
  CANCELLED: '已取消',
  NOSHOW: '爽约',
};
const severityColor: Record<string, string> = { HIGH: 'red', MEDIUM: 'orange', LOW: 'gold' };

const mockPatient: Patient = {
  id: 1,
  name: '张三',
  gender: 1,
  idCard: '110101********1234',
  phone: '138****5678',
  birthDate: '1990-01-01',
  address: '北京市东城区某街道',
  createdAt: '2026-08-20T10:00:00',
};

const fmt = (s?: string | null) => (s ? s.slice(0, 16).replace('T', ' ') : '-');

/**
 * 患者 360 视图（Phase 2）：基本信息 + 预约记录 + 就诊时间线 + 电子病历。
 */
export default function Patient360() {
  const [searchParams] = useSearchParams();
  const [patientId, setPatientId] = useState(searchParams.get('patientId') ?? '1');
  const [patient, setPatient] = useState<Patient | null>(mockPatient);
  const [appts, setAppts] = useState<Appointment[]>(mockAppointments);
  const [visits, setVisits] = useState<Visit[]>(mockVisits);
  const [records, setRecords] = useState<MedicalRecord[]>(mockEmrRecords);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(false);

  const query = async () => {
    const id = Number(patientId);
    if (!Number.isInteger(id) || id <= 0) {
      message.warning('请输入有效的患者 ID');
      return;
    }
    setLoading(true);
    try {
      const [p, a, v, r] = await Promise.all([
        api.get<Patient>(`/patients/${id}`),
        api.get<Appointment[]>('/appointments', { patientId: id }),
        api.get<Visit[]>(`/visits/patient/${id}`),
        api.get<MedicalRecord[]>(`/emr/records/patient/${id}`),
      ]);
      setPatient(p);
      setAppts(a);
      setVisits(v);
      setRecords(r);
      setLive(true);
    } catch {
      setPatient(mockPatient);
      setAppts(mockAppointments);
      setVisits(mockVisits);
      setRecords(mockEmrRecords);
      setLive(false);
      message.info('后端未连接，展示演示数据');
    } finally {
      setLoading(false);
    }
  };

  // 支持 /patient-360?patientId=x 直达定位
  useEffect(() => {
    const id = Number(searchParams.get('patientId'));
    if (Number.isInteger(id) && id > 0) {
      query();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const apptColumns = [
    { title: '预约号', dataIndex: 'appointmentNo' },
    {
      title: '科室/医生',
      render: (_: unknown, r: Appointment) => `${r.deptName ?? '-'} / ${r.doctorName ?? '-'}`,
    },
    {
      title: '就诊',
      render: (_: unknown, r: Appointment) => `${r.visitDate} ${slotText(r.timeSlot)} 第${r.seqNo}号`,
    },
    {
      title: '状态',
      render: (_: unknown, r: Appointment) => (
        <Tag color={statusColor[r.status] ?? 'default'}>{statusText[r.status] ?? r.status}</Tag>
      ),
    },
  ];

  const timelineItems = visits.length
    ? visits.map((v) => ({
        color: v.status === 'COMPLETED' ? 'green' : 'blue',
        children: `${fmt(v.startedAt)} ${v.deptName ?? '-'}：${
          records.find((r) => r.visitId === v.id)?.diagnosis ?? (v.status === 'IN_PROGRESS' ? '就诊中' : '已完成就诊')
        }`,
      }))
    : [{ color: 'gray', children: '暂无就诊记录' }];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        患者 360 视图
      </Title>
      <Space style={{ marginBottom: 16 }}>
        <Input
          prefix={<SearchOutlined />}
          placeholder="患者 ID"
          value={patientId}
          onChange={(e) => setPatientId(e.target.value)}
          style={{ width: 220 }}
          onPressEnter={query}
        />
        <Button type="primary" loading={loading} onClick={query}>
          查询
        </Button>
        <Tag color={live ? 'green' : 'orange'}>{live ? '实时数据' : '演示数据'}</Tag>
      </Space>

      <Row gutter={16}>
        <Col xs={24} md={8}>
          <Card title="基本信息" size="small">
            {loading ? (
              <Spin />
            ) : (
              patient && (
                <Descriptions column={1} size="small">
                  <Descriptions.Item label="姓名">{patient.name}</Descriptions.Item>
                  <Descriptions.Item label="性别">
                    {patient.gender === 1 ? '男' : '女'}
                  </Descriptions.Item>
                  <Descriptions.Item label="出生日期">{patient.birthDate ?? '-'}</Descriptions.Item>
                  <Descriptions.Item label="身份证号">{patient.idCard}</Descriptions.Item>
                  <Descriptions.Item label="手机号">{patient.phone}</Descriptions.Item>
                  <Descriptions.Item label="地址">{patient.address}</Descriptions.Item>
                  <Descriptions.Item label="建档时间">{fmt(patient.createdAt)}</Descriptions.Item>
                </Descriptions>
              )
            )}
          </Card>
        </Col>

        <Col xs={24} md={16}>
          <Card title="就诊时间线" size="small" style={{ marginBottom: 16 }}>
            <Timeline items={timelineItems} />
          </Card>
          <Card title="预约/挂号记录" size="small" style={{ marginBottom: 16 }}>
            <Table rowKey="id" size="small" dataSource={appts} columns={apptColumns} pagination={false} />
          </Card>
          <Card title={<><FileTextOutlined /> 电子病历</>} size="small">
            <List
              locale={{ emptyText: '暂无病历记录' }}
              dataSource={records}
              renderItem={(r) => (
                <List.Item>
                  <List.Item.Meta
                    title={
                      <Space>
                        <Text strong>{r.diagnosis}</Text>
                        <Tag color={r.aiQcScore >= 90 ? 'green' : r.aiQcScore >= 70 ? 'orange' : 'red'}>
                          质控 {r.aiQcScore}
                        </Tag>
                        <Text type="secondary">{r.recordNo}</Text>
                      </Space>
                    }
                    description={
                      <>
                        <Paragraph style={{ marginBottom: 4 }}>
                          <Text type="secondary">主诉：</Text>
                          {r.chiefComplaint}
                        </Paragraph>
                        {r.presentIllness && (
                          <Paragraph style={{ marginBottom: 4 }}>
                            <Text type="secondary">现病史：</Text>
                            {r.presentIllness}
                          </Paragraph>
                        )}
                        <Space wrap>
                          {r.aiIssues?.map((it, i) => (
                            <Tag key={i} color={severityColor[it.severity] ?? 'default'}>
                              {it.field}：{it.message}
                            </Tag>
                          ))}
                        </Space>
                      </>
                    }
                  />
                  <Text type="secondary" style={{ whiteSpace: 'nowrap' }}>
                    {fmt(r.createdAt)}
                  </Text>
                </List.Item>
              )}
            />
          </Card>
        </Col>
      </Row>

      <Row gutter={16} style={{ marginTop: 16 }}>
        <Col xs={24} md={8}>
          <Card title="检验 (LIS)" size="small">
            <Tag color="default">待接入 LIS 系统</Tag>
          </Card>
        </Col>
        <Col xs={24} md={8}>
          <Card title="影像 (PACS)" size="small">
            <Tag color="default">待接入 PACS 系统</Tag>
          </Card>
        </Col>
        <Col xs={24} md={8}>
          <Card title="心电图 (ECG)" size="small">
            <Tag color="default">待接入 ECG AI 判读</Tag>
          </Card>
        </Col>
      </Row>
    </div>
  );
}
