import {
  CalendarOutlined,
  FileTextOutlined,
  HomeOutlined,
  LogoutOutlined,
  MedicineBoxOutlined,
  SafetyCertificateOutlined,
  UserOutlined,
  WalletOutlined,
} from '@ant-design/icons';
import {
  Avatar,
  Button,
  Card,
  Col,
  Descriptions,
  Empty,
  List,
  message,
  Row,
  Space,
  Spin,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { clearToken, clearUser } from '../api/client';
import {
  getMyAppointments,
  getMyBills,
  getMyInfo,
  getMyPrescriptions,
  getMyReports,
} from '../api/patient';
import type {
  Appointment,
  ChargeItem,
  ExamRequest,
  Patient,
  Prescription,
  PrescriptionStatus,
} from '../api/types';

const { Title, Text, Paragraph } = Typography;

const RX_STATUS: Record<PrescriptionStatus, { color: string; text: string }> = {
  CREATED: { color: 'default', text: '已开具' },
  SUBMITTED: { color: 'blue', text: '已提交' },
  PAID: { color: 'cyan', text: '已缴费' },
  REVIEWED: { color: 'geekblue', text: '已审核' },
  DISPENSING: { color: 'orange', text: '发药中' },
  DISPENSED: { color: 'green', text: '已发药' },
  CANCELLED: { color: 'default', text: '已作废' },
};

const APPT_STATUS: Record<string, { color: string; text: string }> = {
  BOOKED: { color: 'blue', text: '已预约' },
  VISITED: { color: 'green', text: '已就诊' },
  CANCELLED: { color: 'default', text: '已取消' },
  NOSHOW: { color: 'red', text: '未到诊' },
};

const EXAM_TYPE_TEXT: Record<string, string> = {
  LIS: '检验',
  PACS: '影像',
  ECG: '心电',
};

type TabKey = 'home' | 'appointment' | 'report' | 'rx' | 'mine';

export default function PatientPortal() {
  const nav = useNavigate();
  const [tab, setTab] = useState<TabKey>('home');
  const [loading, setLoading] = useState(true);
  const [me, setMe] = useState<Patient | null>(null);
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [reports, setReports] = useState<ExamRequest[]>([]);
  const [prescriptions, setPrescriptions] = useState<Prescription[]>([]);
  const [bills, setBills] = useState<ChargeItem[]>([]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [m, a, r, p, b] = await Promise.all([
        getMyInfo(),
        getMyAppointments(),
        getMyReports(),
        getMyPrescriptions(),
        getMyBills(),
      ]);
      setMe(m);
      setAppointments(a);
      setReports(r);
      setPrescriptions(p);
      setBills(b);
    } catch (e) {
      message.error((e as Error).message || '加载失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const onLogout = () => {
    clearToken();
    clearUser();
    nav('/login', { replace: true });
  };

  const genderText = (g?: number) => (g === 1 ? '男' : g === 2 ? '女' : '未知');

  // ========== Tab 内容 ==========

  const homeTab = (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card
        style={{
          background: 'linear-gradient(135deg,#1677ff 0%,#13c2c2 100%)',
          border: 'none',
        }}
      >
        <Space align="center">
          <Avatar size={56} style={{ background: 'rgba(255,255,255,0.3)' }} icon={<UserOutlined />} />
          <div>
            <Title level={4} style={{ color: '#fff', margin: 0 }}>
              {me?.name} 您好
            </Title>
            <Text style={{ color: 'rgba(255,255,255,0.85)' }}>
              {genderText(me?.gender)} · {me?.phone}
            </Text>
          </div>
        </Space>
      </Card>

      <Row gutter={12}>
        <Col span={8}>
          <Card size="small" style={{ textAlign: 'center' }}>
            <CalendarOutlined style={{ fontSize: 22, color: '#1677ff' }} />
            <div style={{ marginTop: 6 }}>
              <Title level={4} style={{ margin: 0 }}>{appointments.length}</Title>
              <Text type="secondary">我的预约</Text>
            </div>
          </Card>
        </Col>
        <Col span={8}>
          <Card size="small" style={{ textAlign: 'center' }}>
            <FileTextOutlined style={{ fontSize: 22, color: '#13c2c2' }} />
            <div style={{ marginTop: 6 }}>
              <Title level={4} style={{ margin: 0 }}>{reports.length}</Title>
              <Text type="secondary">检查报告</Text>
            </div>
          </Card>
        </Col>
        <Col span={8}>
          <Card size="small" style={{ textAlign: 'center' }}>
            <MedicineBoxOutlined style={{ fontSize: 22, color: '#fa8c16' }} />
            <div style={{ marginTop: 6 }}>
              <Title level={4} style={{ margin: 0 }}>{prescriptions.length}</Title>
              <Text type="secondary">电子处方</Text>
            </div>
          </Card>
        </Col>
      </Row>

      <Card size="small" title="健康档案">
        <Descriptions column={1} size="small">
          <Descriptions.Item label="过敏史">{me?.allergyHistory || '无'}</Descriptions.Item>
          <Descriptions.Item label="既往史">{me?.pastHistory || '无'}</Descriptions.Item>
        </Descriptions>
      </Card>

      <Card size="small" title="温馨提示">
        <Text type="secondary">
          互联网医院在线复诊请前往「医生工作台」发起；检验检查结果 24 小时内出报告；急诊请直接到院就诊。
        </Text>
      </Card>
    </Space>
  );

  const appointmentTab = (
    <List
      dataSource={appointments}
      locale={{ emptyText: <Empty description="暂无预约记录" /> }}
      renderItem={(a) => {
        const st = APPT_STATUS[a.status] ?? { color: 'default', text: a.status };
        return (
          <List.Item>
            <List.Item.Meta
              title={
                <Space>
                  <Text strong>{a.deptName ?? '科室'}</Text>
                  <Text type="secondary">· {a.doctorName ?? ''}</Text>
                  <Tag color={st.color}>{st.text}</Tag>
                </Space>
              }
              description={
                <Space direction="vertical" size={2}>
                  <Text>{a.visitDate} · {a.timeSlot} · 序号 {a.seqNo}</Text>
                  <Text type="secondary">预约号 {a.appointmentNo}</Text>
                </Space>
              }
            />
          </List.Item>
        );
      }}
    />
  );

  const reportTab = (
    <List
      dataSource={reports}
      locale={{ emptyText: <Empty description="暂无检查报告" /> }}
      renderItem={(r) => (
        <List.Item>
          <List.Item.Meta
            title={
              <Space>
                <Tag color={r.examType === 'LIS' ? 'blue' : r.examType === 'PACS' ? 'purple' : 'cyan'}>
                  {EXAM_TYPE_TEXT[r.examType] ?? r.examType}
                </Tag>
                <Text strong>{r.itemName}</Text>
              </Space>
            }
            description={
              <Space direction="vertical" size={2}>
                <Text type="secondary">结论：{r.reportConclusion || '见报告'}</Text>
                <Text type="secondary">{r.reportedAt ? `报告时间 ${r.reportedAt}` : ''}</Text>
              </Space>
            }
          />
        </List.Item>
      )}
    />
  );

  const rxTab = (
    <List
      dataSource={prescriptions}
      locale={{ emptyText: <Empty description="暂无处方" /> }}
      renderItem={(p) => {
        const st = RX_STATUS[p.status];
        return (
          <List.Item>
            <List.Item.Meta
              title={
                <Space>
                  <Text strong>{p.diagnosis || '门诊处方'}</Text>
                  <Tag color={st.color}>{st.text}</Tag>
                </Space>
              }
              description={
                <Space direction="vertical" size={2}>
                  <Text>{(p.items ?? []).map((it) => `${it.drugName}×${it.quantity}`).join('、')}</Text>
                  <Text>
                    <Text type="secondary">{p.doctorName ?? ''} 开具</Text>
                    <Text strong style={{ color: '#cf1322' }}> · ¥{(p.totalAmount ?? 0).toFixed(2)}</Text>
                  </Text>
                </Space>
              }
            />
          </List.Item>
        );
      }}
    />
  );

  const mineTab = (
    <Space direction="vertical" size={16} style={{ width: '100%' }}>
      <Card size="small" title="个人信息">
        <Descriptions column={1} size="small">
          <Descriptions.Item label="姓名">{me?.name}</Descriptions.Item>
          <Descriptions.Item label="性别">{genderText(me?.gender)}</Descriptions.Item>
          <Descriptions.Item label="手机号">{me?.phone}</Descriptions.Item>
          <Descriptions.Item label="身份证号">{me?.idCard}</Descriptions.Item>
          <Descriptions.Item label="出生日期">{me?.birthDate || '-'}</Descriptions.Item>
          <Descriptions.Item label="地址">{me?.address || '-'}</Descriptions.Item>
        </Descriptions>
      </Card>

      <Card size="small" title="缴费记录">
        <List
          size="small"
          dataSource={bills.slice(0, 10)}
          locale={{ emptyText: <Empty description="暂无缴费记录" /> }}
          renderItem={(b) => (
            <List.Item>
              <List.Item.Meta
                title={<Text>{b.itemName}</Text>}
                description={<Text type="secondary">{b.paidAt || ''}</Text>}
              />
              <Text strong style={{ color: '#cf1322' }}>¥{b.amount?.toFixed(2)}</Text>
            </List.Item>
          )}
        />
      </Card>

      <Button block danger icon={<LogoutOutlined />} onClick={onLogout}>
        退出登录
      </Button>
    </Space>
  );

  const tabs: { key: TabKey; label: string; icon: React.ReactNode }[] = [
    { key: 'home', label: '首页', icon: <HomeOutlined /> },
    { key: 'appointment', label: '预约', icon: <CalendarOutlined /> },
    { key: 'report', label: '报告', icon: <FileTextOutlined /> },
    { key: 'rx', label: '处方', icon: <MedicineBoxOutlined /> },
    { key: 'mine', label: '我的', icon: <UserOutlined /> },
  ];

  const contentMap: Record<TabKey, React.ReactNode> = {
    home: homeTab,
    appointment: appointmentTab,
    report: reportTab,
    rx: rxTab,
    mine: mineTab,
  };

  return (
    <div style={{ background: '#f0f2f5', minHeight: '100vh' }}>
      <div style={{ maxWidth: 420, margin: '0 auto', minHeight: '100vh', background: '#fff' }}>
        <div
          style={{
            background: 'linear-gradient(135deg,#1677ff 0%,#13c2c2 100%)',
            padding: '16px 16px 24px',
            color: '#fff',
          }}
        >
          <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }}>
            <Space>
              <SafetyCertificateOutlined style={{ fontSize: 22 }} />
              <Text strong style={{ color: '#fff', fontSize: 16 }}>
                智慧医院 · 患者服务
              </Text>
            </Space>
            <Tag color="rgba(255,255,255,0.2)" style={{ color: '#fff', border: 'none' }}>
              <WalletOutlined /> H5
            </Tag>
          </Space>
        </div>

        <div style={{ padding: 16, paddingBottom: 72 }}>
          <Spin spinning={loading}>{contentMap[tab]}</Spin>
        </div>

        <div
          style={{
            position: 'fixed',
            bottom: 0,
            left: 0,
            right: 0,
            margin: '0 auto',
            maxWidth: 420,
            background: '#fff',
            borderTop: '1px solid #f0f0f0',
            display: 'flex',
            padding: '6px 0',
            boxShadow: '0 -2px 8px rgba(0,0,0,0.06)',
          }}
        >
          {tabs.map((t) => {
            const active = tab === t.key;
            return (
              <div
                key={t.key}
                onClick={() => setTab(t.key)}
                style={{
                  flex: 1,
                  textAlign: 'center',
                  cursor: 'pointer',
                  color: active ? '#1677ff' : '#999',
                  padding: '4px 0',
                }}
              >
                <div style={{ fontSize: 20 }}>{t.icon}</div>
                <div style={{ fontSize: 12 }}>{t.label}</div>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
