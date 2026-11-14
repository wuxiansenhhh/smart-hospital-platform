import {
  AlertOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  BankOutlined,
  FormOutlined,
  PlayCircleOutlined,
  PlusOutlined,
  SafetyCertificateOutlined,
  StopOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Col,
  DatePicker,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Select,
  Space,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
} from 'antd';
import dayjs from 'dayjs';
import { useCallback, useEffect, useState } from 'react';
import { searchPatients } from '../api/his';
import * as surgeryApi from '../api/surgery';
import type {
  AnesthesiaRecord,
  AnesthesiaType,
  AsaStatus,
  OperatingRoom,
  Patient,
  RoomStatus,
  Surgery,
  SurgeryApply,
  SurgeryStatus,
  WoundClass,
} from '../api/types';

const { Paragraph, Text } = Typography;

/** 科室选项（对齐种子数据 id） */
const DEPT_OPTIONS = [
  { value: 1, label: '内科' },
  { value: 2, label: '外科' },
  { value: 3, label: '妇产科' },
  { value: 4, label: '儿科' },
  { value: 5, label: '急诊科' },
  { value: 6, label: '眼科' },
  { value: 7, label: '耳鼻喉科' },
  { value: 8, label: '皮肤科' },
];

const ANESTHESIA_OPTIONS: { value: AnesthesiaType; label: string }[] = [
  { value: 'GENERAL', label: '全身麻醉' },
  { value: 'LOCAL', label: '局部浸润' },
  { value: 'EPIDURAL', label: '硬膜外麻醉' },
  { value: 'SPINAL', label: '腰麻' },
  { value: 'NERVE_BLOCK', label: '神经阻滞' },
  { value: 'COMBINED', label: '联合麻醉' },
  { value: 'SEDATION', label: '镇静镇痛' },
];

const ASA_OPTIONS: { value: AsaStatus; label: string }[] = [
  { value: 'I', label: 'I 级（正常健康）' },
  { value: 'II', label: 'II 级（轻度系统疾病）' },
  { value: 'III', label: 'III 级（严重系统疾病）' },
  { value: 'IV', label: 'IV 级（危及生命）' },
  { value: 'V', label: 'V 级（濒危）' },
  { value: 'VI', label: 'VI 级（脑死亡）' },
];

const WOUND_OPTIONS: { value: WoundClass; label: string }[] = [
  { value: 'CLEAN', label: 'I 类 清洁切口' },
  { value: 'CLEAN_CONTAMINATED', label: 'II 类 清洁-污染' },
  { value: 'CONTAMINATED', label: 'III 类 污染' },
  { value: 'DIRTY', label: 'IV 类 污秽-感染' },
];

const STATUS_TEXT: Record<SurgeryStatus, string> = {
  APPLIED: '已申请',
  SCHEDULED: '已排程',
  PRE_OP_READY: '术前就绪',
  IN_PROGRESS: '手术中',
  IN_PACU: '复苏中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
};

const STATUS_COLOR: Record<SurgeryStatus, string> = {
  APPLIED: 'default',
  SCHEDULED: 'blue',
  PRE_OP_READY: 'cyan',
  IN_PROGRESS: 'processing',
  IN_PACU: 'orange',
  COMPLETED: 'green',
  CANCELLED: 'red',
};

const ROOM_STATUS_TEXT: Record<RoomStatus, string> = {
  IDLE: '空闲',
  IN_USE: '使用中',
  CLEANING: '消毒中',
  MAINTENANCE: '维护中',
};

const ROOM_STATUS_COLOR: Record<RoomStatus, string> = {
  IDLE: 'green',
  IN_USE: 'processing',
  CLEANING: 'orange',
  MAINTENANCE: 'default',
};

/** 性别 */
const genderText = (g?: number | null) => (g === 1 ? '男' : g === 2 ? '女' : '-');

/** 时间格式化 */
const fmtTime = (t?: string | null) => (t ? dayjs(t).format('YYYY-MM-DD HH:mm') : '-');

/**
 * 手术麻醉工作站（Phase 6）：手术室看板 / 手术列表（术中操作） / 手术申请（评估+排程）。
 */
export default function OperatingRoom() {
  const [tab, setTab] = useState('rooms');
  const [rooms, setRooms] = useState<OperatingRoom[]>([]);
  const [surgeries, setSurgeries] = useState<Surgery[]>([]);
  const [applies, setApplies] = useState<SurgeryApply[]>([]);
  const [loading, setLoading] = useState(false);
  const [statusFilter, setStatusFilter] = useState<string>('ALL');

  // 弹窗状态
  const [applyModal, setApplyModal] = useState(false);
  const [assessModal, setAssessModal] = useState<SurgeryApply | null>(null);
  const [scheduleModal, setScheduleModal] = useState<SurgeryApply | null>(null);
  const [recordModal, setRecordModal] = useState<Surgery | null>(null);
  const [anesthesiaModal, setAnesthesiaModal] = useState<Surgery | null>(null);
  const [detailModal, setDetailModal] = useState<Surgery | null>(null);

  const [applyForm] = Form.useForm();
  const [assessForm] = Form.useForm();
  const [scheduleForm] = Form.useForm();
  const [recordForm] = Form.useForm();
  const [anesthesiaForm] = Form.useForm();
  const [patientOptions, setPatientOptions] = useState<Patient[]>([]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [rs, ss, as] = await Promise.all([
        surgeryApi.listRooms(),
        surgeryApi.listSurgeries(),
        surgeryApi.listApplies(),
      ]);
      setRooms(rs);
      setSurgeries(ss);
      setApplies(as);
    } catch (e) {
      message.error((e as Error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  // 统计
  const roomStats = {
    total: rooms.length,
    inUse: rooms.filter((r) => r.status === 'IN_USE').length,
    cleaning: rooms.filter((r) => r.status === 'CLEANING').length,
    idle: rooms.filter((r) => r.status === 'IDLE').length,
  };

  // ---------- 患者搜索 ----------
  const onSearchPatient = async (val: string) => {
    try {
      const list = await searchPatients(val);
      setPatientOptions(list);
    } catch {
      /* ignore */
    }
  };

  // ---------- 操作 ----------
  const refresh = async () => {
    await loadAll();
  };

  const doStart = async (id: number) => {
    try {
      await surgeryApi.startSurgery(id);
      message.success('手术已开始，手术室置为使用中');
      await refresh();
    } catch (e) {
      message.error((e as Error).message);
    }
  };

  const doComplete = async (id: number) => {
    try {
      await surgeryApi.completeSurgery(id);
      message.success('手术完成，进入 PACU 复苏');
      await refresh();
    } catch (e) {
      message.error((e as Error).message);
    }
  };

  const doDischargePacu = async (id: number) => {
    try {
      await surgeryApi.dischargePacu(id);
      message.success('复苏完成，已送回病房');
      await refresh();
    } catch (e) {
      message.error((e as Error).message);
    }
  };

  const doCancelApply = async (id: number) => {
    Modal.confirm({
      title: '取消手术申请',
      content: '取消后将释放手术室（如已排程），确定继续？',
      onOk: async () => {
        try {
          await surgeryApi.cancelApply(id);
          message.success('已取消');
          await refresh();
        } catch (e) {
          message.error((e as Error).message);
        }
      },
    });
  };

  const doUpdateRoom = async (id: number, status: RoomStatus) => {
    try {
      await surgeryApi.updateRoomStatus(id, status);
      message.success('手术室状态已更新');
      await refresh();
    } catch (e) {
      message.error((e as Error).message);
    }
  };

  // ---------- 提交表单 ----------
  const submitApply = async () => {
    try {
      const v = await applyForm.validateFields();
      await surgeryApi.applySurgery({
        ...v,
        expectedDate: v.expectedDate ? dayjs(v.expectedDate).format('YYYY-MM-DD') : undefined,
      });
      message.success('手术申请已提交');
      setApplyModal(false);
      applyForm.resetFields();
      await refresh();
    } catch (e) {
      if ((e as { errorFields?: unknown }).errorFields) return;
      message.error((e as Error).message);
    }
  };

  const openAssess = (a: SurgeryApply) => {
    assessForm.resetFields();
    assessForm.setFieldsValue({
      applyId: a.id,
      anesthesiologistId: undefined,
      anesthesiologistName: '刘伟',
      asaStatus: 'II',
    });
    setAssessModal(a);
  };

  const submitAssess = async () => {
    try {
      const v = await assessForm.validateFields();
      await surgeryApi.preOpAssess(v);
      message.success('术前评估完成，状态置为术前就绪');
      setAssessModal(null);
      await refresh();
    } catch (e) {
      if ((e as { errorFields?: unknown }).errorFields) return;
      message.error((e as Error).message);
    }
  };

  const openSchedule = (a: SurgeryApply) => {
    scheduleForm.resetFields();
    scheduleForm.setFieldsValue({
      applyId: a.id,
      surgeonId: undefined,
      surgeonName: '',
      assistantName: '',
      anesthesiologistName: '刘伟',
      scrubNurseName: '王芳',
      circulatingNurseName: '陈丽',
      scheduledStart: dayjs().add(1, 'hour'),
      anesthesiaType: 'GENERAL',
    });
    setScheduleModal(a);
  };

  const submitSchedule = async () => {
    try {
      const v = await scheduleForm.validateFields();
      await surgeryApi.scheduleSurgery({
        ...v,
        scheduledStart: v.scheduledStart
          ? dayjs(v.scheduledStart).format('YYYY-MM-DD HH:mm:ss')
          : undefined,
      });
      message.success('排程完成，已生成手术记录');
      setScheduleModal(null);
      await refresh();
    } catch (e) {
      if ((e as { errorFields?: unknown }).errorFields) return;
      message.error((e as Error).message);
    }
  };

  const openRecord = (s: Surgery) => {
    recordForm.resetFields();
    recordForm.setFieldsValue({
      surgeryId: s.id,
      procedureName: s.procedureName,
      postOpDiagnosis: s.postOpDiagnosis,
      procedureDetail: s.procedureDetail,
      findings: s.findings,
      bloodLoss: s.bloodLoss,
      bloodTransfusion: s.bloodTransfusion,
      urineOutput: s.urineOutput,
      specimen: s.specimen,
      woundClass: s.woundClass || 'CLEAN_CONTAMINATED',
    });
    setRecordModal(s);
  };

  const submitRecord = async () => {
    try {
      const v = await recordForm.validateFields();
      await surgeryApi.saveSurgeryRecord(v);
      message.success('手术记录已保存');
      setRecordModal(null);
      await refresh();
    } catch (e) {
      if ((e as { errorFields?: unknown }).errorFields) return;
      message.error((e as Error).message);
    }
  };

  const openAnesthesia = async (s: Surgery) => {
    anesthesiaForm.resetFields();
    setAnesthesiaModal(s);
    try {
      const rec = await surgeryApi.getAnesthesiaBySurgery(s.id);
      if (rec) {
        anesthesiaForm.setFieldsValue(rec);
      } else {
        anesthesiaForm.setFieldsValue({
          surgeryId: s.id,
          anesthesiologistName: s.anesthesiologistName || '刘伟',
        });
      }
    } catch {
      /* ignore */
    }
  };

  const submitAnesthesia = async () => {
    try {
      const v = await anesthesiaForm.validateFields();
      await surgeryApi.saveAnesthesiaRecord(v);
      message.success('麻醉记录已保存');
      setAnesthesiaModal(null);
      await refresh();
    } catch (e) {
      if ((e as { errorFields?: unknown }).errorFields) return;
      message.error((e as Error).message);
    }
  };

  // ---------- 手术列表（按状态筛选） ----------
  const filteredSurgeries =
    statusFilter === 'ALL'
      ? surgeries
      : surgeries.filter((s) => s.status === statusFilter);

  // ---------- 表格列 ----------
  const surgeryColumns = [
    {
      title: '手术号',
      dataIndex: 'surgeryNo',
      width: 170,
      render: (v: string) => <Text code>{v}</Text>,
    },
    {
      title: '患者',
      width: 110,
      render: (_: unknown, r: Surgery) =>
        `${r.patientName || '-'} / ${genderText(r.gender)}${r.age != null ? `/${r.age}岁` : ''}`,
    },
    { title: '术式', dataIndex: 'procedureName', ellipsis: true },
    { title: '主刀', dataIndex: 'surgeonName', width: 90 },
    { title: '麻醉', dataIndex: 'anesthesiaType', width: 100,
      render: (v?: AnesthesiaType | null) =>
        v ? ANESTHESIA_OPTIONS.find((o) => o.value === v)?.label || v : '-' },
    { title: '手术室', dataIndex: 'roomNo', width: 90 },
    {
      title: '状态',
      dataIndex: 'status',
      width: 100,
      render: (s: SurgeryStatus) => (
        <Tag color={STATUS_COLOR[s]}>{STATUS_TEXT[s]}</Tag>
      ),
    },
    {
      title: '时间',
      width: 140,
      render: (_: unknown, r: Surgery) => fmtTime(r.actualStart || r.scheduledStart),
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right' as const,
      render: (_: unknown, r: Surgery) => (
        <Space size="small" wrap>
          {(r.status === 'SCHEDULED' || r.status === 'PRE_OP_READY') && (
            <Button size="small" type="primary" icon={<PlayCircleOutlined />} onClick={() => doStart(r.id)}>
              开始
            </Button>
          )}
          {r.status === 'IN_PROGRESS' && (
            <>
              <Button size="small" icon={<FormOutlined />} onClick={() => openRecord(r)}>
                术中记录
              </Button>
              <Button size="small" danger icon={<StopOutlined />} onClick={() => doComplete(r.id)}>
                完成
              </Button>
            </>
          )}
          {r.status === 'IN_PACU' && (
            <Button size="small" icon={<CheckCircleOutlined />} onClick={() => doDischargePacu(r.id)}>
              复苏完成
            </Button>
          )}
          {(r.status === 'IN_PROGRESS' || r.status === 'COMPLETED' || r.status === 'IN_PACU') && (
            <Button size="small" icon={<SafetyCertificateOutlined />} onClick={() => openAnesthesia(r)}>
              麻醉记录
            </Button>
          )}
          <Button size="small" type="link" onClick={() => setDetailModal(r)}>
            详情
          </Button>
        </Space>
      ),
    },
  ];

  const applyColumns = [
    {
      title: '申请号',
      dataIndex: 'applyNo',
      width: 170,
      render: (v: string) => <Text code>{v}</Text>,
    },
    {
      title: '患者',
      width: 110,
      render: (_: unknown, r: SurgeryApply) =>
        `${r.patientName || '-'} / ${genderText(r.gender)}${r.age != null ? `/${r.age}岁` : ''}`,
    },
    { title: '术前诊断', dataIndex: 'preOpDiagnosis', ellipsis: true },
    { title: '拟施手术', dataIndex: 'proposedProcedure', ellipsis: true },
    {
      title: '急缓',
      dataIndex: 'urgency',
      width: 80,
      render: (u: number) => (u === 2 ? <Tag color="red">急诊</Tag> : u === 1 ? <Tag color="orange">限期</Tag> : <Tag>择期</Tag>),
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 110,
      render: (s: SurgeryStatus) => <Tag color={STATUS_COLOR[s]}>{STATUS_TEXT[s]}</Tag>,
    },
    {
      title: 'ASA',
      dataIndex: 'asaStatus',
      width: 70,
      render: (a?: AsaStatus | null) => (a ? <Tag color={a === 'I' || a === 'II' ? 'green' : 'orange'}>{a}</Tag> : '-'),
    },
    {
      title: '操作',
      width: 240,
      fixed: 'right' as const,
      render: (_: unknown, r: SurgeryApply) => (
        <Space size="small" wrap>
          {r.status === 'APPLIED' && (
            <>
              <Button size="small" type="primary" ghost icon={<SafetyCertificateOutlined />} onClick={() => openAssess(r)}>
                术前评估
              </Button>
              <Button size="small" icon={<ThunderboltOutlined />} onClick={() => openSchedule(r)}>
                排程
              </Button>
            </>
          )}
          {r.status === 'PRE_OP_READY' && !r.surgeryId && (
            <Button size="small" type="primary" icon={<ThunderboltOutlined />} onClick={() => openSchedule(r)}>
              排程
            </Button>
          )}
          {r.surgeryId && <Tag color="blue">已排程</Tag>}
          {r.status !== 'COMPLETED' && r.status !== 'CANCELLED' && (
            <Button size="small" danger onClick={() => doCancelApply(r.id)}>
              取消
            </Button>
          )}
        </Space>
      ),
    },
  ];

  return (
    <div>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}>
          <Card>
            <Statistic title="手术室总数" value={roomStats.total} prefix={<BankOutlined />} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="使用中" value={roomStats.inUse} valueStyle={{ color: '#1677ff' }} prefix={<AlertOutlined />} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="消毒中" value={roomStats.cleaning} valueStyle={{ color: '#fa8c16' }} prefix={<ClockCircleOutlined />} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="空闲" value={roomStats.idle} valueStyle={{ color: '#52c41a' }} prefix={<CheckCircleOutlined />} />
          </Card>
        </Col>
      </Row>

      <Tabs
        activeKey={tab}
        onChange={setTab}
        items={[
          {
            key: 'rooms',
            label: '手术室看板',
            children: (
              <Row gutter={[16, 16]}>
                {rooms.map((r) => {
                  const cur = surgeries.find((s) => s.id === r.currentSurgeryId);
                  return (
                    <Col key={r.id} xs={24} sm={12} md={8} lg={6}>
                      <Card
                        title={
                          <Space>
                            <BankOutlined />
                            <span>{r.roomName}</span>
                          </Space>
                        }
                        extra={<Tag color={ROOM_STATUS_COLOR[r.status]}>{ROOM_STATUS_TEXT[r.status]}</Tag>}
                        size="small"
                      >
                        <Paragraph style={{ marginBottom: 8 }} type="secondary">
                          编号 {r.roomNo} · {r.laminarFlow || '普通'} · {r.deptName || '-'}
                        </Paragraph>
                        {cur ? (
                          <div>
                            <Text strong>{cur.patientName}</Text>
                            <br />
                            <Text type="secondary">{cur.procedureName}</Text>
                            <br />
                            <Text type="secondary">主刀 {cur.surgeonName} · {fmtTime(cur.actualStart || cur.scheduledStart)}</Text>
                          </div>
                        ) : (
                          <Text type="secondary">空闲可用</Text>
                        )}
                        <div style={{ marginTop: 12 }}>
                          {r.status === 'CLEANING' && (
                            <Button size="small" type="primary" onClick={() => doUpdateRoom(r.id, 'IDLE')}>
                              消毒完成
                            </Button>
                          )}
                          {r.status === 'IDLE' && (
                            <Button size="small" onClick={() => doUpdateRoom(r.id, 'MAINTENANCE')}>
                              设为维护
                            </Button>
                          )}
                          {r.status === 'MAINTENANCE' && (
                            <Button size="small" onClick={() => doUpdateRoom(r.id, 'IDLE')}>
                              恢复空闲
                            </Button>
                          )}
                        </div>
                      </Card>
                    </Col>
                  );
                })}
              </Row>
            ),
          },
          {
            key: 'surgeries',
            label: '手术列表',
            children: (
              <>
                <Tabs
                  size="small"
                  activeKey={statusFilter}
                  onChange={setStatusFilter}
                  style={{ marginBottom: 12 }}
                  items={[
                    { key: 'ALL', label: '全部' },
                    { key: 'SCHEDULED', label: '已排程' },
                    { key: 'PRE_OP_READY', label: '术前就绪' },
                    { key: 'IN_PROGRESS', label: '手术中' },
                    { key: 'IN_PACU', label: '复苏中' },
                    { key: 'COMPLETED', label: '已完成' },
                    { key: 'CANCELLED', label: '已取消' },
                  ]}
                />
                <Table
                  rowKey="id"
                  size="small"
                  loading={loading}
                  dataSource={filteredSurgeries}
                  columns={surgeryColumns}
                  pagination={{ pageSize: 10 }}
                  scroll={{ x: 1300 }}
                />
              </>
            ),
          },
          {
            key: 'applies',
            label: (
              <Space>
                <span>手术申请</span>
                <Button size="small" type="primary" icon={<PlusOutlined />} onClick={() => setApplyModal(true)}>
                  新建申请
                </Button>
              </Space>
            ),
            children: (
              <Table
                rowKey="id"
                size="small"
                loading={loading}
                dataSource={applies}
                columns={applyColumns}
                pagination={{ pageSize: 10 }}
                scroll={{ x: 1200 }}
              />
            ),
          },
        ]}
      />

      {/* 新建手术申请 */}
      <Modal
        title="新建手术申请"
        open={applyModal}
        onOk={submitApply}
        onCancel={() => setApplyModal(false)}
        width={640}
        destroyOnClose
      >
        <Form form={applyForm} layout="vertical" size="small" initialValues={{ urgency: 0, deptId: 2 }}>
          <Form.Item label="患者" name="patientId" rules={[{ required: true, message: '请选择患者' }]}>
            <Select
              showSearch
              placeholder="输入姓名/身份证搜索患者"
              filterOption={false}
              onSearch={onSearchPatient}
              notFoundContent={null}
              options={patientOptions.map((p) => ({
                value: p.id,
                label: `${p.name}（${genderText(p.gender)} / ${p.idCard}）`,
              }))}
            />
          </Form.Item>
          <Form.Item label="申请科室" name="deptId" rules={[{ required: true }]}>
            <Select options={DEPT_OPTIONS} />
          </Form.Item>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label="术前诊断" name="preOpDiagnosis" rules={[{ required: true, message: '请填写术前诊断' }]}>
                <Input />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label="拟施手术" name="proposedProcedure" rules={[{ required: true, message: '请填写拟施手术' }]}>
                <Input />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label="手术部位" name="surgerySite">
                <Input />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="体位" name="patientPosition">
                <Input placeholder="仰卧位/俯卧位" />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="急缓" name="urgency">
                <Select
                  options={[
                    { value: 0, label: '择期' },
                    { value: 1, label: '限期' },
                    { value: 2, label: '急诊' },
                  ]}
                />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item label="预计手术日期" name="expectedDate">
                <DatePicker style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="拟施麻醉" name="proposedAnesthesia">
                <Input placeholder="如 全身麻醉" />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="备注" name="note">
                <Input />
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Modal>

      {/* 术前评估 */}
      <Modal
        title={`术前评估 · ${assessModal?.patientName || ''}`}
        open={!!assessModal}
        onOk={submitAssess}
        onCancel={() => setAssessModal(null)}
        width={640}
        destroyOnClose
      >
        <Form form={assessForm} layout="vertical" size="small">
          <Form.Item name="applyId" hidden>
            <InputNumber />
          </Form.Item>
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item label="ASA 分级" name="asaStatus" rules={[{ required: true }]}>
                <Select options={ASA_OPTIONS} />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="麻醉医师ID" name="anesthesiologistId" rules={[{ required: true }]}>
                <InputNumber style={{ width: '100%' }} placeholder="如 1" />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="麻醉医师姓名" name="anesthesiologistName">
                <Input />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="既往史/合并症" name="pastHistory">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item label="过敏史" name="allergy">
            <Input />
          </Form.Item>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label="气道评估" name="airway">
                <Input placeholder="Mallampati I-IV" />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label="麻醉方案" name="anesthesiaPlan">
                <Input />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="检验/检查摘要" name="labSummary">
            <Input.TextArea rows={2} />
          </Form.Item>
        </Form>
      </Modal>

      {/* 排程 */}
      <Modal
        title={`手术排程 · ${scheduleModal?.patientName || ''}（${scheduleModal?.proposedProcedure || ''}）`}
        open={!!scheduleModal}
        onOk={submitSchedule}
        onCancel={() => setScheduleModal(null)}
        width={660}
        destroyOnClose
      >
        <Form form={scheduleForm} layout="vertical" size="small">
          <Form.Item name="applyId" hidden>
            <InputNumber />
          </Form.Item>
          <Form.Item label="手术室" name="roomId" rules={[{ required: true }]}>
            <Select
              options={rooms
                .filter((r) => r.status === 'IDLE')
                .map((r) => ({ value: r.id, label: `${r.roomName}（${r.laminarFlow || '普通'}）` }))}
              placeholder="仅可选空闲手术室"
            />
          </Form.Item>
          <Row gutter={12}>
            <Col span={6}>
              <Form.Item label="主刀ID" name="surgeonId" rules={[{ required: true }]}>
                <InputNumber style={{ width: '100%' }} placeholder="医生ID" />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="主刀姓名" name="surgeonName">
                <Input />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="一助姓名" name="assistantName">
                <Input />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="麻醉医师" name="anesthesiologistName">
                <Input />
              </Form.Item>
            </Col>
          </Row>
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item label="洗手护士" name="scrubNurseName">
                <Input />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="巡回护士" name="circulatingNurseName">
                <Input />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="麻醉方式" name="anesthesiaType" rules={[{ required: true }]}>
                <Select options={ANESTHESIA_OPTIONS} />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="计划开始时间" name="scheduledStart" rules={[{ required: true }]}>
            <DatePicker showTime style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>

      {/* 术中/术后记录 */}
      <Modal
        title={`手术记录 · ${recordModal?.patientName || ''}（${recordModal?.procedureName || ''}）`}
        open={!!recordModal}
        onOk={submitRecord}
        onCancel={() => setRecordModal(null)}
        width={720}
        destroyOnClose
      >
        <Form form={recordForm} layout="vertical" size="small">
          <Form.Item name="surgeryId" hidden>
            <InputNumber />
          </Form.Item>
          <Row gutter={12}>
            <Col span={12}>
              <Form.Item label="实施手术名称" name="procedureName">
                <Input />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item label="术后诊断" name="postOpDiagnosis">
                <Input />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="手术经过" name="procedureDetail">
            <Input.TextArea rows={4} />
          </Form.Item>
          <Form.Item label="术中 findings" name="findings">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Row gutter={12}>
            <Col span={6}>
              <Form.Item label="出血量(ml)" name="bloodLoss">
                <InputNumber style={{ width: '100%' }} min={0} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="输血量(ml)" name="bloodTransfusion">
                <InputNumber style={{ width: '100%' }} min={0} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="尿量(ml)" name="urineOutput">
                <InputNumber style={{ width: '100%' }} min={0} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item label="切口分级" name="woundClass">
                <Select options={WOUND_OPTIONS} />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="标本送检" name="specimen">
            <Input />
          </Form.Item>
        </Form>
      </Modal>

      {/* 麻醉记录 */}
      <Modal
        title={`麻醉记录 · ${anesthesiaModal?.patientName || ''}（${anesthesiaModal?.procedureName || ''}）`}
        open={!!anesthesiaModal}
        onOk={submitAnesthesia}
        onCancel={() => setAnesthesiaModal(null)}
        width={720}
        destroyOnClose
        footer={[
          <Button key="start" onClick={() => anesthesiaModal && surgeryApi.startAnesthesia(anesthesiaModal.id).then(() => message.success('麻醉已开始'))}>
            开始麻醉
          </Button>,
          <Button key="finish" onClick={() => anesthesiaModal && surgeryApi.finishAnesthesia(anesthesiaModal.id).then(() => message.success('麻醉已结束'))}>
            结束麻醉
          </Button>,
          <Button key="cancel" onClick={() => setAnesthesiaModal(null)}>
            取消
          </Button>,
          <Button key="save" type="primary" onClick={submitAnesthesia}>
            保存记录
          </Button>,
        ]}
      >
        <Form form={anesthesiaForm} layout="vertical" size="small">
          <Form.Item name="surgeryId" hidden>
            <InputNumber />
          </Form.Item>
          <Form.Item label="麻醉医师" name="anesthesiologistName">
            <Input />
          </Form.Item>
          <Form.Item label="诱导用药" name="induction">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item label="维持用药" name="maintenance">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item label="麻醉事件（插管/拔管/低血压等）" name="events">
            <Input.TextArea rows={3} />
          </Form.Item>
          <Form.Item label="生命体征摘要" name="vitalSigns">
            <Input.TextArea rows={2} placeholder="BP/HR/SpO2 ..." />
          </Form.Item>
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item label="输液量(ml)" name="infusionVolume">
                <InputNumber style={{ width: '100%' }} min={0} />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="并发症" name="complication">
                <Input />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label="术后去向" name="postOpAssessment">
                <Input placeholder="送回病房/PACU/ICU" />
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Modal>

      {/* 手术详情 */}
      <Modal
        title={`手术详情 · ${detailModal?.surgeryNo || ''}`}
        open={!!detailModal}
        onCancel={() => setDetailModal(null)}
        footer={null}
        width={760}
      >
        {detailModal && (
          <>
          <Descriptions size="small" column={2} bordered>
            <Descriptions.Item label="患者">{detailModal.patientName}</Descriptions.Item>
            <Descriptions.Item label="术式">{detailModal.procedureName}</Descriptions.Item>
            <Descriptions.Item label="主刀">{detailModal.surgeonName}</Descriptions.Item>
            <Descriptions.Item label="一助">{detailModal.assistantName || '-'}</Descriptions.Item>
            <Descriptions.Item label="麻醉医师">{detailModal.anesthesiologistName || '-'}</Descriptions.Item>
            <Descriptions.Item label="麻醉方式">
              {detailModal.anesthesiaType
                ? ANESTHESIA_OPTIONS.find((o) => o.value === detailModal.anesthesiaType)?.label
                : '-'}
            </Descriptions.Item>
            <Descriptions.Item label="ASA">{detailModal.asaStatus || '-'}</Descriptions.Item>
            <Descriptions.Item label="切口分级">
              {detailModal.woundClass
                ? WOUND_OPTIONS.find((o) => o.value === detailModal.woundClass)?.label
                : '-'}
            </Descriptions.Item>
            <Descriptions.Item label="手术室">{detailModal.roomNo}</Descriptions.Item>
            <Descriptions.Item label="状态">
              <Tag color={STATUS_COLOR[detailModal.status]}>{STATUS_TEXT[detailModal.status]}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="开始时间">{fmtTime(detailModal.actualStart)}</Descriptions.Item>
            <Descriptions.Item label="结束时间">{fmtTime(detailModal.actualEnd)}</Descriptions.Item>
            <Descriptions.Item label="术前诊断" span={2}>{detailModal.preOpDiagnosis}</Descriptions.Item>
            <Descriptions.Item label="术后诊断" span={2}>{detailModal.postOpDiagnosis || '-'}</Descriptions.Item>
            <Descriptions.Item label="手术经过" span={2}>
              <Paragraph style={{ whiteSpace: 'pre-wrap', marginBottom: 0 }}>
                {detailModal.procedureDetail || '-'}
              </Paragraph>
            </Descriptions.Item>
            <Descriptions.Item label="术中 findings" span={2}>
              {detailModal.findings || '-'}
            </Descriptions.Item>
            <Descriptions.Item label="出血量">{detailModal.bloodLoss ?? '-'} ml</Descriptions.Item>
            <Descriptions.Item label="输血量">{detailModal.bloodTransfusion ?? '-'} ml</Descriptions.Item>
            <Descriptions.Item label="尿量">{detailModal.urineOutput ?? '-'} ml</Descriptions.Item>
            <Descriptions.Item label="标本">{detailModal.specimen || '-'}</Descriptions.Item>
          </Descriptions>

          {/* 三方安全核查区 */}
          <Card
            size="small"
            title="🔐 三方安全核查"
            style={{ marginTop: 16 }}
            extra={
              detailModal.safetyCheckDone ? (
                <Tag color="green">✅ 三方已签字 · {fmtTime(detailModal.safetyCheckTime)}</Tag>
              ) : (
                <Tag color="orange">⚠ 请主刀/麻醉/巡回护士依次签字</Tag>
              )
            }
          >
            <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
              {([
                { key: 'surgeon', role: 'SURGEON' as const, label: '主刀医生',
                  done: !!detailModal.surgeonChecked, time: detailModal.surgeonCheckTime },
                { key: 'anes', role: 'ANESTHESIOLOGIST' as const, label: '麻醉医生',
                  done: !!detailModal.anesthesiologistChecked, time: detailModal.anesthesiologistCheckTime },
                { key: 'nurse', role: 'NURSE' as const, label: '巡回护士',
                  done: !!detailModal.nurseChecked, time: detailModal.nurseCheckTime },
              ]).map((slot) => (
                <div
                  key={slot.key}
                  style={{
                    flex: 1,
                    minWidth: 180,
                    padding: 12,
                    border: slot.done ? '1px solid #52c41a' : '1px dashed #d9d9d9',
                    borderRadius: 8,
                    background: slot.done ? '#f6ffed' : '#fafafa',
                  }}
                >
                  <div style={{ fontWeight: 600, marginBottom: 6 }}>
                    {slot.done ? '✅' : '⬜'} {slot.label}
                  </div>
                  {slot.done ? (
                    <>
                      <div style={{ color: '#555', fontSize: 12 }}>已签字：{fmtTime(slot.time)}</div>
                      <Button
                        size="small"
                        type="link"
                        danger
                        onClick={async () => {
                          await surgeryApi.undoSafetyCheck(detailModal.id, slot.role);
                          message.success(`${slot.label} 签字已撤销`);
                          const refreshed = await surgeryApi.getSurgery(detailModal.id);
                          setDetailModal(refreshed);
                        }}
                      >
                        撤销签字
                      </Button>
                    </>
                  ) : (
                    <Button
                      size="small"
                      type="primary"
                      onClick={async () => {
                        await surgeryApi.safetyCheck(detailModal.id, slot.role);
                        message.success(`${slot.label} 签字完成`);
                        const refreshed = await surgeryApi.getSurgery(detailModal.id);
                        setDetailModal(refreshed);
                      }}
                    >
                      我来签字
                    </Button>
                  )}
                </div>
              ))}
            </div>
            {detailModal.safetyCheckDone && (
              <Alert
                style={{ marginTop: 12 }}
                type="success"
                showIcon
                message="三方安全核查已完成！手术可进入 IN_PROGRESS"
              />
            )}
          </Card>
          </>
        )}
      </Modal>
    </div>
  );
}
