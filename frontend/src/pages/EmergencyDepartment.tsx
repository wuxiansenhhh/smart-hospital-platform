import {
  AlertOutlined,
  ApiOutlined,
  DesktopOutlined,
  FormOutlined,
  HeartOutlined,
  ReloadOutlined,
  ThunderboltOutlined,
  RocketOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Badge,
  Button,
  Card,
  Col,
  Descriptions,
  Form,
  Input,
  InputNumber,
  message,
  Modal,
  Row,
  Segmented,
  Select,
  Space,
  Spin,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getDepartments, getDoctors } from '../api';
import { listBeds } from '../api/inpatient';
import { searchPatients } from '../api/his';
import {
  admitObservation,
  activateChannel,
  completeRescue,
  completeVisit,
  dischargeObservation,
  listActiveVisits,
  listChannelRescues,
  listOngoingObservations,
  listOngoingRescues,
  listTriage,
  recordChannelNode,
  receiveVisit,
  saveEmergencyEmr,
  startRescue,
  transferToInpatient,
  triage,
  updateObservationProgress,
} from '../api/emergency';
import type {
  ChannelRescue,
  Department,
  EmergencyObservation,
  EmergencyRescue,
  EmergencyTriage,
  EmergencyVisit,
  InpatientAdmission,
} from '../api/types';

const { Title, Text, Paragraph } = Typography;
const { TextArea } = Input;

// 急诊级别颜色与说明
const triageLevelMeta: Record<string, { color: string; text: string; time: string }> = {
  I: { color: 'red', text: 'I 级 濒危', time: '立即抢救' },
  II: { color: 'volcano', text: 'II 级 危重', time: '10 分钟内' },
  III: { color: 'orange', text: 'III 级 急症', time: '30 分钟内' },
  IV: { color: 'gold', text: 'IV 级 亚急症', time: '1 小时内' },
  V: { color: 'green', text: 'V 级 非紧急', time: '2 小时内' },
};

const greenChannelText: Record<string, string> = {
  NONE: '',
  CHEST_PAIN: '胸痛中心',
  STROKE: '卒中中心',
  TRAUMA: '创伤中心',
};

// 绿色通道时间节点按钮配置
const channelNodeButtons: Record<string, { key: string; label: string; timeField: keyof EmergencyRescue }[]> = {
  CHEST_PAIN: [
    { key: 'ecg', label: 'ECG心电图', timeField: 'ecgTime' },
    { key: 'troponin', label: '肌钙蛋白', timeField: 'troponinTime' },
    { key: 'thrombolysis', label: '溶栓', timeField: 'thrombolysisTime' },
    { key: 'cath_lab', label: '导管室(PACI)', timeField: 'cathLabTime' },
  ],
  STROKE: [
    { key: 'ct', label: '头颅CT', timeField: 'ctTime' },
    { key: 'rtpa', label: 'rt-PA溶栓', timeField: 'rtpaTime' },
    { key: 'thrombectomy', label: '取栓', timeField: 'thrombectomyTime' },
  ],
  TRAUMA: [
    { key: 'ecg', label: 'ECG', timeField: 'ecgTime' },
    { key: 'ct', label: '全身CT', timeField: 'ctTime' },
    { key: 'cath_lab', label: '手术', timeField: 'cathLabTime' },
  ],
};

const visitStatusTag = (s: string) => {
  const map: Record<string, { color: string; text: string }> = {
    WAITING: { color: 'default', text: '待接诊' },
    IN_TREATMENT: { color: 'processing', text: '诊疗中' },
    RESCUING: { color: 'red', text: '抢救中' },
    OBSERVING: { color: 'blue', text: '留观中' },
    COMPLETED: { color: 'green', text: '已结束' },
  };
  const v = map[s] ?? { color: 'default', text: s };
  return <Tag color={v.color}>{v.text}</Tag>;
};

const fmt = (s?: string | null) => (s ? s.slice(0, 16).replace('T', ' ') : '-');

/**
 * 急诊科工作站：分诊台 / 就诊列表 / 抢救室 / 留观室。
 */
export default function EmergencyDepartment() {
  const [tab, setTab] = useState<string>('triage');
  const [loading, setLoading] = useState(true);

  // 分诊
  const [triageForm] = Form.useForm();
  const [patients, setPatients] = useState<{ id: number; name: string; idCard: string }[]>([]);
  const [triaging, setTriaging] = useState(false);
  const [triageResult, setTriageResult] = useState<EmergencyTriage | null>(null);
  const [triageList, setTriageList] = useState<EmergencyTriage[]>([]);

  // 就诊
  const [visits, setVisits] = useState<EmergencyVisit[]>([]);
  const [emrTarget, setEmrTarget] = useState<EmergencyVisit | null>(null);
  const [emrForm] = Form.useForm();
  const [emrSaving, setEmrSaving] = useState(false);
  const [completeTarget, setCompleteTarget] = useState<EmergencyVisit | null>(null);
  const [completeForm] = Form.useForm();

  // 抢救
  const [rescues, setRescues] = useState<EmergencyRescue[]>([]);
  const [rescueTarget, setRescueTarget] = useState<EmergencyVisit | null>(null);
  const [rescueForm] = Form.useForm();
  const [rescueSaving, setRescueSaving] = useState(false);

  // 留观
  const [observations, setObservations] = useState<EmergencyObservation[]>([]);
  const [obsTarget, setObsTarget] = useState<EmergencyVisit | null>(null);
  const [obsForm] = Form.useForm();
  const [obsSaving, setObsSaving] = useState(false);
  const [progressTarget, setProgressTarget] = useState<EmergencyObservation | null>(null);
  const [progressText, setProgressText] = useState('');

  // 绿色通道
  const [channelRescues, setChannelRescues] = useState<ChannelRescue[]>([]);

  // 转住院
  const [transferTarget, setTransferTarget] = useState<EmergencyVisit | null>(null);
  const [transferForm] = Form.useForm();
  const [transferSaving, setTransferSaving] = useState(false);
  const [depts, setDepts] = useState<Department[]>([]);
  const [doctors, setDoctors] = useState<{ id: number; name: string; title: string }[]>([]);
  const [beds, setBeds] = useState<{ id: number; bedNo: string; roomNo?: string }[]>([]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      // 绿色通道监控列表每次都刷新
      listChannelRescues().then(setChannelRescues).catch(() => {});
      if (tab === 'triage') {
        setTriageList(await listTriage());
      } else if (tab === 'visits') {
        setVisits(await listActiveVisits());
      } else if (tab === 'rescue') {
        setRescues(await listOngoingRescues());
      } else if (tab === 'observation') {
        setObservations(await listOngoingObservations());
      }
    } catch {
      // 静默
    } finally {
      setLoading(false);
    }
  }, [tab]);

  // 加载转住院用的科室/医生/床位
  useEffect(() => {
    getDepartments()
      .then((list) => setDepts(list))
      .catch(() => setDepts([]));
    listBeds()
      .then((list) => setBeds(list))
      .catch(() => setBeds([]));
  }, []);

  // 选科室后加载医生
  const onDeptChange = async (deptId: number) => {
    try {
      const ds = await getDoctors(deptId);
      setDoctors(ds);
    } catch {
      setDoctors([]);
    }
  };

  // 绿色通道节点点击
  const onRecordNode = async (rescueId: number, node: string) => {
    Modal.confirm({
      title: `记录 ${channelNodeButtons.CHEST_PAIN.find((b) => b.key === node)?.label ?? node} 时间`,
      content: '确认记录当前时间？（可在后续手动修改）',
      okText: '确认记录',
      cancelText: '取消',
      onOk: async () => {
        try {
          await recordChannelNode(rescueId, node);
          message.success('节点已记录');
          load();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '记录失败');
        }
      },
    });
  };

  // 激活绿色通道
  const onActivateChannel = async (rescueId: number, channel: string) => {
    try {
      await activateChannel(rescueId, channel);
      message.success(`已激活${greenChannelText[channel]}，计时开始`);
      load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '激活失败');
    }
  };

  // 一键转住院
  const onTransferToInpatient = async () => {
    try {
      const values = await transferForm.validateFields();
      setTransferSaving(true);
      const admission = await transferToInpatient({
        visitId: transferTarget!.id,
        deptId: values.deptId,
        doctorId: values.doctorId,
        bedId: values.bedId,
      });
      const adm = admission as unknown as InpatientAdmission;
      message.success(`转住院成功！住院号 ${adm.admissionNo}，床位 ${adm.deptName ?? ''} ${adm.bedId ?? ''}`);
      setTransferTarget(null);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '转住院失败');
    } finally {
      setTransferSaving(false);
    }
  };

  useEffect(() => {
    load();
  }, [load]);

  // 加载患者
  useEffect(() => {
    searchPatients()
      .then((list) =>
        setPatients(list.map((p) => ({ id: p.id, name: p.name, idCard: p.idCard }))),
      )
      .catch(() => setPatients([]));
  }, []);

  // 分诊提交
  const onTriage = async () => {
    try {
      const values = await triageForm.validateFields();
      setTriaging(true);
      const result = await triage(values);
      setTriageResult(result);
      message.success(`分诊完成：${result.triageLevel} 级，评分 ${result.score}`);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '分诊失败');
    } finally {
      setTriaging(false);
    }
  };

  // 接诊
  const onReceive = async (v: EmergencyVisit) => {
    try {
      await receiveVisit(v.id);
      message.success(`已接诊：${v.patientName}`);
      load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '接诊失败');
    }
  };

  // 保存急诊病历
  const onSaveEmr = async () => {
    try {
      const values = await emrForm.validateFields();
      setEmrSaving(true);
      await saveEmergencyEmr({ visitId: emrTarget!.id, ...values });
      message.success('急诊病历已保存');
      setEmrTarget(null);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '保存失败');
    } finally {
      setEmrSaving(false);
    }
  };

  // 结束就诊
  const onComplete = async () => {
    try {
      const values = await completeForm.validateFields();
      await completeVisit({ visitId: completeTarget!.id, ...values });
      message.success('就诊已结束');
      setCompleteTarget(null);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '结束失败');
    }
  };

  // 发起抢救
  const onStartRescue = async () => {
    try {
      const values = await rescueForm.validateFields();
      setRescueSaving(true);
      await startRescue({ visitId: rescueTarget!.id, ...values });
      message.success('抢救已启动，就诊状态切换为抢救中');
      setRescueTarget(null);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '启动抢救失败');
    } finally {
      setRescueSaving(false);
    }
  };

  // 收住留观
  const onAdmitObs = async () => {
    try {
      const values = await obsForm.validateFields();
      setObsSaving(true);
      await admitObservation({ visitId: obsTarget!.id, ...values });
      message.success('已收住留观');
      setObsTarget(null);
      load();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '收住留观失败');
    } finally {
      setObsSaving(false);
    }
  };

  // 更新留观病程
  const onUpdateProgress = async () => {
    if (!progressTarget || !progressText.trim()) return;
    try {
      await updateObservationProgress(progressTarget.id, progressText);
      message.success('病程已更新');
      setProgressTarget(null);
      setProgressText('');
      load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '更新失败');
    }
  };

  const triageCols = [
    { title: '分诊号', dataIndex: 'triageNo', key: 'no' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    { title: '主诉', dataIndex: 'chiefComplaint', key: 'complaint', ellipsis: true },
    {
      title: '生命体征',
      key: 'vitals',
      render: (_: unknown, t: EmergencyTriage) =>
        `T${t.temperature ?? '-'} P${t.pulse ?? '-'} R${t.respiration ?? '-'} BP${t.systolic ?? '-'}/${t.diastolic ?? '-'} SpO2${t.spo2 ?? '-'}`,
    },
    {
      title: '级别',
      dataIndex: 'triageLevel',
      key: 'level',
      render: (l: string) => {
        const m = triageLevelMeta[l];
        return m ? <Tag color={m.color}>{m.text}</Tag> : l;
      },
    },
    {
      title: '绿色通道',
      dataIndex: 'greenChannel',
      key: 'channel',
      render: (c: string) =>
        c && c !== 'NONE' ? <Tag color="magenta">{greenChannelText[c]}</Tag> : <Text type="secondary">-</Text>,
    },
    { title: '评分', dataIndex: 'score', key: 'score', render: (s: number) => <Text strong>{s}</Text> },
    { title: '分诊时间', dataIndex: 'triageTime', key: 'time', render: (v: string) => fmt(v) },
  ];

  const visitCols = [
    { title: '就诊号', dataIndex: 'visitNo', key: 'no' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    { title: '主诉', dataIndex: 'chiefComplaint', key: 'complaint', ellipsis: true },
    {
      title: '级别',
      dataIndex: 'triageLevel',
      key: 'level',
      render: (l: string) => {
        const m = triageLevelMeta[l];
        return m ? <Tag color={m.color}>{m.text}</Tag> : l;
      },
    },
    { title: '状态', dataIndex: 'status', key: 'status', render: (s: string) => visitStatusTag(s) },
    { title: '医生', dataIndex: 'doctorName', key: 'doctor', render: (v?: string) => v ?? '-' },
    {
      title: '操作',
      key: 'action',
      render: (_: unknown, v: EmergencyVisit) => (
        <Space wrap>
          {v.status === 'WAITING' && (
            <Button size="small" type="primary" onClick={() => onReceive(v)}>接诊</Button>
          )}
          {v.status !== 'WAITING' && v.status !== 'COMPLETED' && (
            <>
              <Button size="small" icon={<FormOutlined />} onClick={() => { emrForm.resetFields(); setEmrTarget(v); }}>病历</Button>
              {v.triageLevel === 'I' && v.status !== 'RESCUING' && (
                <Button size="small" danger icon={<ThunderboltOutlined />} onClick={() => { rescueForm.resetFields(); setRescueTarget(v); }}>抢救</Button>
              )}
              {v.status !== 'OBSERVING' && v.status !== 'RESCUING' && (
                <Button size="small" icon={<DesktopOutlined />} onClick={() => { obsForm.resetFields(); setObsTarget(v); }}>收留观</Button>
              )}
              {/* 一键转住院：抢救中时不可转 */}
              {v.status !== 'RESCUING' && (
                <Button
                  size="small"
                  type="primary"
                  ghost
                  icon={<RocketOutlined />}
                  onClick={() => {
                    transferForm.resetFields();
                    setTransferTarget(v);
                  }}
                >转住院</Button>
              )}
              <Button size="small" type="link" onClick={() => { completeForm.resetFields(); setCompleteTarget(v); }}>结束</Button>
            </>
          )}
        </Space>
      ),
    },
  ];

  // 统计
  const levelCount = (l: string) => triageList.filter((t) => t.triageLevel === l).length;

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        急诊科工作站
      </Title>

      <Tabs
        activeKey={tab}
        onChange={setTab}
        items={[
          {
            key: 'triage',
            label: <Space><ApiOutlined /> 预检分诊台</Space>,
            children: (
              <>
                <Card title="分诊录入（自动计算级别与绿色通道）" size="small" style={{ marginBottom: 16 }}>
                  <Form form={triageForm} layout="vertical" size="small" initialValues={{ consciousness: '清醒' }}>
                    <Row gutter={12}>
                      <Col span={8}>
                        <Form.Item name="patientId" label="患者" rules={[{ required: true, message: '请选择患者' }]}>
                          <Select showSearch optionFilterProp="label" placeholder="选择患者"
                            options={patients.map((p) => ({ value: p.id, label: `${p.name}（${p.idCard}）` }))} />
                        </Form.Item>
                      </Col>
                      <Col span={16}>
                        <Form.Item name="chiefComplaint" label="主诉" rules={[{ required: true, message: '请输入主诉' }]}>
                          <Input placeholder="如：突发胸痛2小时，大汗淋漓" />
                        </Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="temperature" label="体温℃"><InputNumber min={30} max={45} step={0.1} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="pulse" label="脉搏"><InputNumber min={20} max={240} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="respiration" label="呼吸"><InputNumber min={5} max={60} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="systolic" label="收缩压"><InputNumber min={30} max={260} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="diastolic" label="舒张压"><InputNumber min={20} max={180} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="spo2" label="血氧%"><InputNumber min={50} max={100} style={{ width: '100%' }} /></Form.Item>
                      </Col>
                      <Col span={4}>
                        <Form.Item name="consciousness" label="意识"><Input placeholder="清醒/嗜睡/昏迷" /></Form.Item>
                      </Col>
                    </Row>
                    <Button type="primary" icon={<ThunderboltOutlined />} loading={triaging} onClick={onTriage}>智能分诊</Button>
                  </Form>
                </Card>

                {triageResult && (
                  <Alert
                    type={triageResult.triageLevel === 'I' ? 'error' : triageResult.triageLevel === 'II' ? 'warning' : 'success'}
                    showIcon
                    icon={<AlertOutlined />}
                    style={{ marginBottom: 16 }}
                    message={
                      <Space>
                        <Text strong>分诊结果：{triageLevelMeta[triageResult.triageLevel]?.text}</Text>
                        <Text>评分 {triageResult.score}</Text>
                        {triageResult.greenChannel !== 'NONE' && (
                          <Tag color="magenta">绿色通道：{greenChannelText[triageResult.greenChannel]}</Tag>
                        )}
                        <Text type="secondary">{triageLevelMeta[triageResult.triageLevel]?.time}</Text>
                      </Space>
                    }
                    description={triageResult.rationale}
                  />
                )}

                <Row gutter={8} style={{ marginBottom: 12 }}>
                  {(['I', 'II', 'III', 'IV', 'V'] as const).map((l) => {
                    const m = triageLevelMeta[l];
                    return (
                      <Col key={l} span={4}>
                        <Card size="small" style={{ borderColor: m.color }}>
                          <Statistic title={m.text} value={levelCount(l)} valueStyle={{ color: undefined }} />
                        </Card>
                      </Col>
                    );
                  })}
                </Row>

                <Card title="分诊记录" size="small" extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}>
                  <Table rowKey="id" size="small" loading={loading} dataSource={triageList} columns={triageCols} pagination={{ pageSize: 8 }} scroll={{ x: 900 }} />
                </Card>
              </>
            ),
          },
          {
            key: 'visits',
            label: <Space><HeartOutlined /> 急诊就诊</Space>,
            children: (
              <Card title="待处理/进行中就诊" size="small" extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}>
                <Table rowKey="id" size="small" loading={loading} dataSource={visits} columns={visitCols} pagination={false} scroll={{ x: 1000 }} />
              </Card>
            ),
          },
          {
            key: 'rescue',
            label: <Space><ThunderboltOutlined /> 抢救室 <Badge count={rescues.length} color="#ff4d4f" /></Space>,
            children: (
              <>
                {/* 绿色通道监控面板 */}
                {channelRescues.length > 0 && (
                  <Card
                    title={
                      <Space>
                        <Tag color="magenta">绿色通道监控</Tag>
                        <Text type="secondary" style={{ fontSize: 13 }}>
                          胸痛中心 D2B ≤ 90min · 卒中中心 DNT ≤ 60min
                        </Text>
                      </Space>
                    }
                    size="small"
                    style={{ marginBottom: 12 }}
                    extra={<Button size="small" icon={<ReloadOutlined />} onClick={load}>刷新</Button>}
                  >
                    <Table<ChannelRescue>
                      rowKey="id"
                      size="small"
                      pagination={false}
                      dataSource={channelRescues}
                      scroll={{ x: 1100 }}
                      columns={[
                        { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
                        {
                          title: '绿色通道',
                          dataIndex: 'greenChannel',
                          key: 'channel',
                          render: (c: string) =>
                            <Tag color="magenta">{greenChannelText[c] ?? c}</Tag>,
                        },
                        {
                          title: '开始→激活',
                          key: 'gap',
                          render: (_: unknown, r: ChannelRescue) => {
                            if (!r.channelActivated) return <Text type="secondary">-</Text>;
                            const gap = Math.max(0,
                              Math.round(
                                (new Date(r.channelActivated).getTime() - new Date(r.startTime).getTime()) / 60000,
                              ),
                            );
                            return <Text strong>{gap} min</Text>;
                          },
                        },
                        {
                          title: 'ECG',
                          dataIndex: 'ecgTime',
                          key: 'ecg',
                          render: (v?: string | null) => v ? <Text>{fmt(v)}</Text> : <Text type="secondary">待记录</Text>,
                        },
                        {
                          title: 'D2B(分钟)',
                          dataIndex: 'd2bMinutes',
                          key: 'd2b',
                          render: (v: number | null | undefined, r: ChannelRescue) => {
                            if (v == null) return <Text type="secondary">-</Text>;
                            if (r.greenChannel !== 'CHEST_PAIN') return <Text type="secondary">N/A</Text>;
                            return (
                              <Space>
                                <Text strong style={{ color: v <= 90 ? '#52c41a' : '#ff4d4f' }}>{v}</Text>
                                <Tag color={v <= 90 ? 'green' : 'red'}>{v <= 90 ? '达标' : '超标'}</Tag>
                              </Space>
                            );
                          },
                        },
                        {
                          title: 'DNT(分钟)',
                          dataIndex: 'dntMinutes',
                          key: 'dnt',
                          render: (v: number | null | undefined, r: ChannelRescue) => {
                            if (v == null) return <Text type="secondary">-</Text>;
                            if (r.greenChannel !== 'STROKE') return <Text type="secondary">N/A</Text>;
                            return (
                              <Space>
                                <Text strong style={{ color: v <= 60 ? '#52c41a' : '#ff4d4f' }}>{v}</Text>
                                <Tag color={v <= 60 ? 'green' : 'red'}>{v <= 60 ? '达标' : '超标'}</Tag>
                              </Space>
                            );
                          },
                        },
                        {
                          title: '总达标',
                          dataIndex: 'channelOnTarget',
                          key: 'target',
                          render: (v?: boolean | null) => {
                            if (v == null) return <Text type="secondary">计时中</Text>;
                            return v ? <Tag color="green">✓ 达标</Tag> : <Tag color="red">✗ 超标</Tag>;
                          },
                        },
                      ]}
                    />
                  </Card>
                )}

                {/* 抢救中患者卡片 */}
                <Card title="抢救中患者" size="small" extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}>
                  {rescues.length === 0 ? (
                    <Alert type="info" message="暂无抢救中患者" />
                  ) : (
                    <Row gutter={[12, 12]}>
                      {rescues.map((r) => {
                        const channel = r.greenChannel ?? 'NONE';
                        const nodeBtns = channelNodeButtons[channel] ?? [];
                        const isChest = channel === 'CHEST_PAIN';
                        const isStroke = channel === 'STROKE';
                        return (
                          <Col key={r.id} xs={24} md={12}>
                            <Card
                              size="small"
                              title={
                                <Space>
                                  <Tag color="red">抢救中</Tag>
                                  {r.patientName}
                                  {channel !== 'NONE' && (
                                    <Tag color="magenta">{greenChannelText[channel]}</Tag>
                                  )}
                                </Space>
                              }
                              style={{ borderLeft: channel !== 'NONE' ? '3px solid #eb2f96' : undefined }}
                            >
                              <Descriptions size="small" column={1} bordered>
                                <Descriptions.Item label="抢救号">{r.rescueNo}</Descriptions.Item>
                                <Descriptions.Item label="主抢救医生">{r.leadDoctor ?? '-'}</Descriptions.Item>
                                <Descriptions.Item label="诊断">{r.rescueDiagnosis ?? '-'}</Descriptions.Item>
                                <Descriptions.Item label="抢救经过">{r.rescueProcess ?? '-'}</Descriptions.Item>
                                <Descriptions.Item label="用药">{r.medications ?? '-'}</Descriptions.Item>
                                <Descriptions.Item label="开始时间">{fmt(r.startTime)}</Descriptions.Item>
                                {channel !== 'NONE' && r.channelActivated && (
                                  <Descriptions.Item label="绿色通道激活">{fmt(r.channelActivated)}</Descriptions.Item>
                                )}
                                {isChest && r.d2bMinutes != null && (
                                  <Descriptions.Item label="D2B(进门→球囊)">
                                    <Text strong style={{ color: r.d2bMinutes <= 90 ? '#52c41a' : '#ff4d4f' }}>
                                      {r.d2bMinutes} 分钟
                                    </Text>
                                    <Tag color={r.d2bMinutes <= 90 ? 'green' : 'red'} style={{ marginLeft: 8 }}>
                                      {r.d2bMinutes <= 90 ? '达标 ≤90min' : '超标 >90min'}
                                    </Tag>
                                  </Descriptions.Item>
                                )}
                                {isStroke && r.dntMinutes != null && (
                                  <Descriptions.Item label="DNT(进门→溶栓)">
                                    <Text strong style={{ color: r.dntMinutes <= 60 ? '#52c41a' : '#ff4d4f' }}>
                                      {r.dntMinutes} 分钟
                                    </Text>
                                    <Tag color={r.dntMinutes <= 60 ? 'green' : 'red'} style={{ marginLeft: 8 }}>
                                      {r.dntMinutes <= 60 ? '达标 ≤60min' : '超标 >60min'}
                                    </Tag>
                                  </Descriptions.Item>
                                )}
                              </Descriptions>

                              {/* 绿色通道节点按钮组 */}
                              <div style={{ marginTop: 10 }}>
                                <Text type="secondary" style={{ fontSize: 12 }}>
                                  {channel !== 'NONE' ? '📌 记录时间节点' : '💡 激活绿色通道以开启计时'}
                                </Text>
                                {channel === 'NONE' ? (
                                  <Space style={{ marginTop: 6 }} wrap>
                                    <Button size="small" type="primary" ghost onClick={() => onActivateChannel(r.id, 'CHEST_PAIN')}>
                                      🫀 胸痛中心
                                    </Button>
                                    <Button size="small" danger ghost onClick={() => onActivateChannel(r.id, 'STROKE')}>
                                      🧠 卒中中心
                                    </Button>
                                    <Button size="small" onClick={() => onActivateChannel(r.id, 'TRAUMA')}>
                                      🩸 创伤中心
                                    </Button>
                                  </Space>
                                ) : (
                                  <Space style={{ marginTop: 6 }} wrap>
                                    {nodeBtns.map((btn) => {
                                      const timeVal = (r as unknown as Record<string, unknown>)[btn.timeField];
                                      return (
                                        <Button
                                          key={btn.key}
                                          size="small"
                                          type={timeVal ? 'default' : 'primary'}
                                          onClick={() => onRecordNode(r.id, btn.key)}
                                        >
                                          {timeVal ? '✓ ' : ''}{btn.label}
                                        </Button>
                                      );
                                    })}
                                  </Space>
                                )}
                              </div>

                              <Button type="primary" danger block style={{ marginTop: 12 }} icon={<ThunderboltOutlined />}
                                onClick={async () => {
                                  try {
                                    await completeRescue(r.id, { outcome: r.outcome ?? '抢救成功' });
                                    message.success('抢救结束，记录已归档');
                                    load();
                                  } catch (e) {
                                    message.error(e instanceof Error ? e.message : '结束失败');
                                  }
                                }}>结束抢救</Button>
                            </Card>
                          </Col>
                        );
                      })}
                    </Row>
                  )}
                </Card>
              </>
            ),
          },
          {
            key: 'observation',
            label: <Space><DesktopOutlined /> 留观室 <Badge count={observations.length} color="#1677ff" /></Space>,
            children: (
              <Card title="在观患者" size="small" extra={<Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>}>
                <Table rowKey="id" size="small" loading={loading} dataSource={observations} pagination={false} scroll={{ x: 900 }}
                  columns={[
                    { title: '留观号', dataIndex: 'obsNo', key: 'no' },
                    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
                    { title: '床位', dataIndex: 'bedNo', key: 'bed', render: (v?: string) => v ?? '-' },
                    { title: '诊断', dataIndex: 'obsDiagnosis', key: 'diag', ellipsis: true },
                    { title: '入观时间', dataIndex: 'admitTime', key: 'admit', render: (v: string) => fmt(v) },
                    {
                      title: '操作',
                      key: 'action',
                      render: (_: unknown, o: EmergencyObservation) => (
                        <Space>
                          <Button size="small" onClick={() => { setProgressTarget(o); setProgressText(''); }}>记病程</Button>
                          <Button size="small" type="link" onClick={async () => {
                            try {
                              await dischargeObservation(o.id, 'DISCHARGED', '好转离观');
                              message.success('已离观');
                              load();
                            } catch (e) { message.error(e instanceof Error ? e.message : '离观失败'); }
                          }}>离观</Button>
                        </Space>
                      ),
                    },
                  ]}
                />
              </Card>
            ),
          },
        ]}
      />

      {/* 急诊病历弹窗 */}
      <Modal title={`急诊病历 · ${emrTarget?.patientName ?? ''}`} open={!!emrTarget} width={720}
        okText="保存" cancelText="取消" confirmLoading={emrSaving} onOk={onSaveEmr} onCancel={() => setEmrTarget(null)} forceRender>
        <Form form={emrForm} layout="vertical" size="small" initialValues={{ chiefComplaint: emrTarget?.chiefComplaint }}>
          <Form.Item name="chiefComplaint" label="主诉"><Input /></Form.Item>
          <Form.Item name="presentIllness" label="现病史"><TextArea rows={3} /></Form.Item>
          <Form.Item name="pastHistory" label="既往史"><TextArea rows={2} /></Form.Item>
          <Form.Item name="physicalExam" label="体格检查"><TextArea rows={3} /></Form.Item>
          <Form.Item name="diagnosis" label="急诊诊断"><TextArea rows={2} /></Form.Item>
          <Form.Item name="treatmentPlan" label="处理意见"><TextArea rows={3} /></Form.Item>
        </Form>
      </Modal>

      {/* 结束就诊弹窗 */}
      <Modal title={`结束就诊 · ${completeTarget?.patientName ?? ''}`} open={!!completeTarget} width={520}
        okText="确认结束" cancelText="取消" onOk={onComplete} onCancel={() => setCompleteTarget(null)} forceRender>
        <Form form={completeForm} layout="vertical" size="small">
          <Form.Item name="diagnosis" label="最终诊断" rules={[{ required: true, message: '请输入诊断' }]}>
            <TextArea rows={2} />
          </Form.Item>
          <Form.Item name="treatmentPlan" label="处理意见"><TextArea rows={2} /></Form.Item>
          <Form.Item name="outcome" label="转归" rules={[{ required: true, message: '请选择转归' }]}>
            <Select options={[
              { value: 'HOME', label: '回家' },
              { value: 'OBSERVATION', label: '留观' },
              { value: 'ADMISSION', label: '转住院' },
              { value: 'TRANSFER', label: '转院' },
              { value: 'DEATH', label: '死亡' },
            ]} />
          </Form.Item>
        </Form>
      </Modal>

      {/* 发起抢救弹窗 */}
      <Modal title={`发起抢救 · ${rescueTarget?.patientName ?? ''}`} open={!!rescueTarget} width={640}
        okText="启动抢救" cancelText="取消" confirmLoading={rescueSaving} onOk={onStartRescue} onCancel={() => setRescueTarget(null)} forceRender>
        <Form form={rescueForm} layout="vertical" size="small" initialValues={{ leadDoctor: '', nurses: '' }}>
          <Row gutter={12}>
            <Col span={8}>
              <Form.Item name="leadDoctor" label="主抢救医生"><Input placeholder="如：李强" /></Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item name="anesthesiologist" label="麻醉医生"><Input placeholder="如：王敏" /></Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item name="nurses" label="抢救护士"><Input placeholder="多人逗号分隔" /></Form.Item>
            </Col>
          </Row>
          <Form.Item name="rescueDiagnosis" label="抢救诊断"><TextArea rows={2} /></Form.Item>
          <Form.Item name="rescueProcess" label="抢救经过"><TextArea rows={3} placeholder="胸外按压、电除颤、气管插管..." /></Form.Item>
          <Form.Item name="medications" label="抢救用药"><TextArea rows={2} placeholder="肾上腺素1mg iv..." /></Form.Item>
          <Form.Item name="outcome" label="转归"><Input placeholder="如：抢救成功待PCI" /></Form.Item>
        </Form>
      </Modal>

      {/* 收住留观弹窗 */}
      <Modal title={`收住留观 · ${obsTarget?.patientName ?? ''}`} open={!!obsTarget} width={520}
        okText="收住" cancelText="取消" confirmLoading={obsSaving} onOk={onAdmitObs} onCancel={() => setObsTarget(null)} forceRender>
        <Form form={obsForm} layout="vertical" size="small">
          <Form.Item name="bedNo" label="留观床位"><Input placeholder="如：留观-01" /></Form.Item>
          <Form.Item name="obsDiagnosis" label="留观诊断"><Input /></Form.Item>
          <Form.Item name="obsProgress" label="初始病程"><TextArea rows={2} /></Form.Item>
        </Form>
      </Modal>

      {/* 记病程弹窗 */}
      <Modal title={`留观病程 · ${progressTarget?.patientName ?? ''}`} open={!!progressTarget} width={520}
        okText="追加" cancelText="取消" onOk={onUpdateProgress} onCancel={() => setProgressTarget(null)}>
        <Input.TextArea rows={4} value={progressText} onChange={(e) => setProgressText(e.target.value)}
          placeholder="追加一条病程记录（自动附带时间戳）" />
        {progressTarget?.obsProgress && (
          <Paragraph type="secondary" style={{ marginTop: 12, whiteSpace: 'pre-wrap', fontSize: 12 }}>
            当前病程：{'\n'}{progressTarget.obsProgress}
          </Paragraph>
        )}
      </Modal>

      {/* 一键转住院弹窗 */}
      <Modal
        title={`🚀 急诊一键转住院 · ${transferTarget?.patientName ?? ''}`}
        open={!!transferTarget}
        width={600}
        okText="确认转住院"
        cancelText="取消"
        confirmLoading={transferSaving}
        onOk={onTransferToInpatient}
        onCancel={() => setTransferTarget(null)}
        forceRender
      >
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 12 }}
          message="系统将自动完成"
          description={
            <ul style={{ margin: 0, paddingLeft: 18 }}>
              <li>生成住院登记记录，分配住院号</li>
              <li>急诊就诊状态自动更新为"已结束 · 转住院"</li>
              <li>床位自动标记为已占用</li>
            </ul>
          }
        />
        <Form form={transferForm} layout="vertical" size="small">
          <Form.Item name="deptId" label="转入科室" rules={[{ required: true, message: '请选择科室' }]}>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder="选择目标科室"
              onChange={(v) => { onDeptChange(v); transferForm.setFieldsValue({ doctorId: undefined }); }}
              options={depts.map((d) => ({ value: d.id, label: d.name }))}
            />
          </Form.Item>
          <Form.Item name="doctorId" label="主管医生" rules={[{ required: true, message: '请选择医生' }]}>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder={doctors.length === 0 ? '请先选择科室' : '选择主管医生'}
              disabled={doctors.length === 0}
              options={doctors.map((doc) => ({ value: doc.id, label: `${doc.name}（${doc.title}）` }))}
            />
          </Form.Item>
          <Form.Item name="bedId" label="分配床位" rules={[{ required: true, message: '请选择床位' }]}>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder="请选择床位"
              options={beds.map((b) => ({
                value: b.id,
                label: `${b.roomNo ?? ''} ${b.bedNo}`.trim() || b.bedNo,
              }))}
            />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
