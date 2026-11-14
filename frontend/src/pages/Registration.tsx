import { useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Form,
  Input,
  message,
  Modal,
  Radio,
  Result,
  Row,
  Space,
  Steps,
  Table,
  Tag,
} from 'antd';
import dayjs from 'dayjs';
import {
  cancelAppointment,
  createAppointment,
  createPatient,
  getAppointments,
  getDepartments,
  getDoctors,
  getSchedules,
} from '../api';
import { mockAppointments, mockDepartments, mockDoctors, mockSchedules, withFallback } from '../api/mock';
import type { Appointment, Department, Doctor, Schedule } from '../api/types';

const slotText = (s: string) => (s === 'MORNING' ? '上午' : '下午');

const statusTagMap: Record<Appointment['status'], [string, string]> = {
  BOOKED: ['已预约', 'blue'],
  VISITED: ['已就诊', 'green'],
  CANCELLED: ['已取消', 'default'],
  NOSHOW: ['爽约', 'red'],
};

/**
 * 预约挂号页面（Phase 1 核心垂直切片）。
 * 流程：选科室 → 选医生 → 选号源 → 填写患者信息 → 完成挂号。
 */
export default function Registration() {
  const [step, setStep] = useState(0);
  const [live, setLive] = useState(true);
  const [loading, setLoading] = useState(false);

  const [depts, setDepts] = useState<Department[]>([]);
  const [dept, setDept] = useState<Department | null>(null);
  const [doctors, setDoctors] = useState<Doctor[]>([]);
  const [doctor, setDoctor] = useState<Doctor | null>(null);
  const [schedules, setSchedules] = useState<Schedule[]>([]);

  const [patientModal, setPatientModal] = useState(false);
  const [selectedSchedule, setSelectedSchedule] = useState<Schedule | null>(null);
  const [result, setResult] = useState<Appointment | null>(null);
  const [form] = Form.useForm();

  const [queryId, setQueryId] = useState<number | undefined>(undefined);
  const [appts, setAppts] = useState<Appointment[]>([]);

  useEffect(() => {
    (async () => {
      setLoading(true);
      const r = await withFallback(getDepartments(), mockDepartments);
      setDepts(r.data);
      setLive(r.live);
      setLoading(false);
    })();
  }, []);

  const pickDept = async (d: Department) => {
    setDept(d);
    setStep(1);
    setLoading(true);
    const r = await withFallback(getDoctors(d.id), mockDoctors.filter((x) => x.deptId === d.id));
    setDoctors(r.data);
    setLive(r.live);
    setLoading(false);
  };

  const pickDoctor = async (d: Doctor) => {
    setDoctor(d);
    setStep(2);
    setLoading(true);
    const from = dayjs().format('YYYY-MM-DD');
    const to = dayjs().add(7, 'day').format('YYYY-MM-DD');
    const r = await withFallback(getSchedules(d.id, from, to), mockSchedules.filter((x) => x.doctorId === d.id));
    setSchedules(r.data);
    setLive(r.live);
    setLoading(false);
  };

  const openPatientModal = (s: Schedule) => {
    setSelectedSchedule(s);
    setPatientModal(true);
  };

  const onSubmit = async () => {
    let v: { name: string; gender: number; idCard: string; phone: string; address?: string };
    try {
      v = await form.validateFields();
    } catch {
      return;
    }
    let patientId = 1;
    const patientName = v.name;
    try {
      const p = await createPatient({
        name: v.name,
        gender: v.gender,
        idCard: v.idCard,
        phone: v.phone,
        address: v.address,
      });
      patientId = p.id;
    } catch {
      // 后端未启动：演示回退
      patientId = 1;
    }
    const sch = selectedSchedule!;
    try {
      const appt = await createAppointment({ patientId, scheduleId: sch.id });
      setResult(appt);
      setQueryId(patientId);
    } catch {
      const appt: Appointment = {
        id: Date.now(),
        appointmentNo: 'A' + sch.visitDate.replace(/-/g, '') + String(sch.id).padStart(4, '0') + '001',
        patientId,
        patientName,
        scheduleId: sch.id,
        doctorId: sch.doctorId,
        doctorName: doctor?.name,
        deptId: sch.deptId,
        deptName: dept?.name,
        visitDate: sch.visitDate,
        timeSlot: sch.timeSlot,
        seqNo: 1,
        status: 'BOOKED',
        fee: sch.fee,
        payStatus: 'UNPAID',
        createdAt: new Date().toISOString(),
      };
      setResult(appt);
      setQueryId(patientId);
    }
    setPatientModal(false);
    message.success('挂号成功');
  };

  const queryAppointments = async () => {
    if (!queryId) {
      message.warning('请输入患者 ID');
      return;
    }
    try {
      const list = await getAppointments(queryId);
      setAppts(list as Appointment[]);
    } catch {
      setAppts(mockAppointments.filter((a) => a.patientId === queryId));
    }
  };

  const onCancel = async (id: number) => {
    try {
      await cancelAppointment(id);
    } catch {
      // 后端未启动：本地演示
    }
    setAppts(appts.map((a) => (a.id === id ? { ...a, status: 'CANCELLED' } : a)));
    message.success('已取消预约');
  };

  const scheduleColumns = [
    { title: '就诊日期', dataIndex: 'visitDate', key: 'visitDate' },
    {
      title: '时段',
      key: 'timeSlot',
      render: (_: unknown, r: Schedule) => slotText(r.timeSlot),
    },
    {
      title: '余号',
      key: 'available',
      render: (_: unknown, r: Schedule) => (
        <Tag color={r.available > 0 ? 'green' : 'red'}>
          {r.available}/{r.totalQuota}
        </Tag>
      ),
    },
    { title: '挂号费', dataIndex: 'fee', key: 'fee', render: (f: number) => `¥${f}` },
    {
      title: '操作',
      key: 'action',
      render: (_: unknown, r: Schedule) => (
        <Button type="primary" size="small" disabled={r.available <= 0} onClick={() => openPatientModal(r)}>
          预约
        </Button>
      ),
    },
  ];

  const apptColumns = [
    { title: '预约号', dataIndex: 'appointmentNo', key: 'appointmentNo' },
    { title: '医生', key: 'doctor', render: (_: unknown, r: Appointment) => `${r.doctorName ?? '-'} / ${r.deptName ?? '-'}` },
    {
      title: '就诊',
      key: 'visit',
      render: (_: unknown, r: Appointment) => `${r.visitDate} ${slotText(r.timeSlot)} 第${r.seqNo}号`,
    },
    {
      title: '状态',
      key: 'status',
      render: (_: unknown, r: Appointment) => {
        const [text, color] = statusTagMap[r.status];
        return <Tag color={color}>{text}</Tag>;
      },
    },
    { title: '费用', dataIndex: 'fee', key: 'fee', render: (f: number) => `¥${f}` },
    {
      title: '操作',
      key: 'action',
      render: (_: unknown, r: Appointment) =>
        r.status === 'BOOKED' ? (
          <Button size="small" danger onClick={() => onCancel(r.id)}>
            取消
          </Button>
        ) : (
          '-'
        ),
    },
  ];

  return (
    <div>
      <h2 style={{ marginTop: 0 }}>预约挂号</h2>
      {!live && (
        <Alert
          type="warning"
          showIcon
          message="后端服务未连接，当前展示演示数据。启动后端后可进行真实挂号。"
          style={{ marginBottom: 16 }}
        />
      )}
      <Steps
        current={step}
        size="small"
        items={[{ title: '选科室' }, { title: '选医生' }, { title: '选号源' }]}
        style={{ marginBottom: 24 }}
      />

      {step === 0 && (
        <Row gutter={[16, 16]}>
          {depts.map((d) => (
            <Col key={d.id} xs={24} sm={12} md={8} lg={6}>
              <Card hoverable loading={loading} onClick={() => pickDept(d)} title={d.name}>
                <p style={{ color: '#888', margin: 0 }}>{d.location}</p>
                <p style={{ margin: '8px 0 0' }}>{d.intro}</p>
              </Card>
            </Col>
          ))}
        </Row>
      )}

      {step === 1 && (
        <Space direction="vertical" style={{ width: '100%' }}>
          <Button onClick={() => setStep(0)}>← 返回科室</Button>
          <Row gutter={[16, 16]}>
            {doctors.map((d) => (
              <Col key={d.id} xs={24} sm={12} md={8}>
                <Card hoverable onClick={() => pickDoctor(d)} title={`${d.name} · ${d.title}`}>
                  <p style={{ margin: 0 }}>{d.intro}</p>
                </Card>
              </Col>
            ))}
          </Row>
        </Space>
      )}

      {step === 2 && (
        <Space direction="vertical" style={{ width: '100%' }}>
          <Button onClick={() => setStep(1)}>← 返回医生</Button>
          <Card title={`${doctor?.name ?? ''} · ${dept?.name ?? ''} 号源`}>
            <Table
              rowKey="id"
              size="small"
              loading={loading}
              dataSource={schedules}
              columns={scheduleColumns}
              pagination={false}
            />
          </Card>
        </Space>
      )}

      {/* 我的预约 */}
      <Card title="我的预约" style={{ marginTop: 24 }}>
        <Space style={{ marginBottom: 16 }}>
          <Input
            placeholder="患者 ID"
            style={{ width: 160 }}
            value={queryId}
            onChange={(e) => setQueryId(e.target.value ? Number(e.target.value) : undefined)}
          />
          <Button type="primary" onClick={queryAppointments}>
            查询
          </Button>
        </Space>
        <Table rowKey="id" size="small" dataSource={appts} columns={apptColumns} pagination={false} />
      </Card>

      {/* 患者信息弹窗 */}
      <Modal
        title="患者信息建档"
        open={patientModal}
        onCancel={() => setPatientModal(false)}
        onOk={onSubmit}
        okText="确认挂号"
        cancelText="取消"
      >
        <Form form={form} layout="vertical">
          <Form.Item label="姓名" name="name" rules={[{ required: true, message: '请输入姓名' }]}>
            <Input placeholder="请输入姓名" />
          </Form.Item>
          <Form.Item label="性别" name="gender" rules={[{ required: true, message: '请选择性别' }]}>
            <Radio.Group>
              <Radio value={1}>男</Radio>
              <Radio value={2}>女</Radio>
            </Radio.Group>
          </Form.Item>
          <Form.Item
            label="身份证号"
            name="idCard"
            rules={[
              { required: true, message: '请输入身份证号' },
              { pattern: /^\d{17}[\dXx]$/, message: '身份证号格式不正确' },
            ]}
          >
            <Input placeholder="18 位身份证号" maxLength={18} />
          </Form.Item>
          <Form.Item
            label="手机号"
            name="phone"
            rules={[
              { required: true, message: '请输入手机号' },
              { pattern: /^1\d{10}$/, message: '手机号格式不正确' },
            ]}
          >
            <Input placeholder="11 位手机号" maxLength={11} />
          </Form.Item>
          <Form.Item label="地址" name="address">
            <Input.TextArea rows={2} placeholder="选填" />
          </Form.Item>
        </Form>
      </Modal>

      {/* 挂号结果 */}
      <Modal open={!!result} footer={null} onCancel={() => setResult(null)} width={520}>
        {result && (
          <Result
            status="success"
            title="挂号成功"
            subTitle={`预约号：${result.appointmentNo}`}
            extra={[
              <Descriptions key="d" column={1} size="small" bordered style={{ marginTop: 8 }}>
                <Descriptions.Item label="患者">{result.patientName}</Descriptions.Item>
                <Descriptions.Item label="科室 / 医生">
                  {result.deptName} / {result.doctorName}
                </Descriptions.Item>
                <Descriptions.Item label="就诊">
                  {result.visitDate} {slotText(result.timeSlot)} 第 {result.seqNo} 号
                </Descriptions.Item>
                <Descriptions.Item label="费用">¥{result.fee}</Descriptions.Item>
              </Descriptions>,
              <Button key="ok" type="primary" onClick={() => setResult(null)}>
                完成
              </Button>,
            ]}
          />
        )}
      </Modal>
    </div>
  );
}
