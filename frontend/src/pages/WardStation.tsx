import {
  FormOutlined,
  ReloadOutlined,
  StopOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons';
import {
  Alert,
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
  Space,
  Spin,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import {
  cancelOrder,
  checkOrder,
  executeOrder,
  undoCheckOrder,
  undoExecuteOrder,
  createNursingRecord,
  listActiveOrders,
  listCheckedOrders,
  listExecutedOrders,
  listHistoryOrders,
  listInHospital,
  listNursingByAdmission,
  stopOrder,
} from '../api/inpatient';
import type {
  InpatientAdmission,
  InpatientOrder,
  NursingRecord,
  OrderCategory,
} from '../api/types';

const { Title, Text, Paragraph } = Typography;

const orderTypeText: Record<string, string> = { LONG_TERM: '长期', TEMPORARY: '临时' };
const categoryText: Record<OrderCategory, string> = {
  DRUG: '药品',
  EXAM: '检查/检验',
  TREATMENT: '治疗',
  NURSING: '护理',
};
const categoryColor: Record<OrderCategory, string> = {
  DRUG: 'blue',
  EXAM: 'purple',
  TREATMENT: 'orange',
  NURSING: 'green',
};

const fmt = (s?: string | null) => (s ? s.slice(0, 16).replace('T', ' ') : '-');

/** 简易 MEWS 早期预警评分（体温/脉搏/呼吸/收缩压/意识） */
function mewsScore(r: {
  temperature?: number | null;
  pulse?: number | null;
  respiration?: number | null;
  systolic?: number | null;
  consciousness?: string | null;
}): number {
  let s = 0;
  const t = r.temperature ?? 36.5;
  s += t < 35 ? 3 : t <= 36 ? 1 : t <= 38.4 ? 0 : t <= 38.5 ? 1 : 2;
  const p = r.pulse ?? 70;
  s += p < 40 ? 2 : p <= 50 ? 1 : p <= 100 ? 0 : p <= 110 ? 1 : p <= 129 ? 2 : 3;
  const rr = r.respiration ?? 16;
  s += rr < 8 ? 3 : rr <= 11 ? 1 : rr <= 20 ? 0 : rr <= 25 ? 2 : 3;
  const sbp = r.systolic ?? 120;
  s += sbp < 70 ? 3 : sbp <= 80 ? 2 : sbp <= 100 ? 1 : sbp <= 199 ? 0 : 2;
  if (r.consciousness && r.consciousness !== '清醒') s += 2;
  return s;
}

const mewsRisk = (score: number) => {
  if (score <= 1) return { color: 'green', text: '低风险', level: 'LOW' };
  if (score <= 4) return { color: 'orange', text: '需关注', level: 'MEDIUM' };
  if (score <= 6) return { color: 'red', text: '需紧急评估', level: 'HIGH' };
  return { color: 'red', text: '立即抢救', level: 'CRITICAL' };
};

/**
 * 护士工作站：管床患者列表 → 医嘱执行（停止/取消）→ 护理记录录入 + AI MEWS 风险预警。
 */
export default function WardStation() {
  const [patients, setPatients] = useState<InpatientAdmission[]>([]);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState<'orders' | 'nursing' | 'patient'>('orders');

  const [orders, setOrders] = useState<InpatientOrder[]>([]);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [orderTab, setOrderTab] = useState<'ACTIVE' | 'CHECKED' | 'EXECUTED' | 'HISTORY'>('ACTIVE');

  const [selected, setSelected] = useState<InpatientAdmission | null>(null);
  const [nursing, setNursing] = useState<NursingRecord[]>([]);
  const [nursingLoading, setNursingLoading] = useState(false);
  const [nurseForm] = Form.useForm();
  const [nurseSaving, setNurseSaving] = useState(false);
  const [nurseModalOpen, setNurseModalOpen] = useState(false);

  const loadPatients = useCallback(async () => {
    setLoading(true);
    try {
      const list = await listInHospital();
      setPatients(list);
      setSelected((prev) => prev ?? list[0] ?? null);
    } catch {
      setPatients([]);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadOrders = useCallback(async () => {
    setOrdersLoading(true);
    try {
      const [active, checked, executed, history] = await Promise.all([
        listActiveOrders().catch(() => [] as InpatientOrder[]),
        listCheckedOrders().catch(() => [] as InpatientOrder[]),
        listExecutedOrders().catch(() => [] as InpatientOrder[]),
        listHistoryOrders().catch(() => [] as InpatientOrder[]),
      ]);
      setOrders([...active, ...checked, ...executed, ...history]);
    } catch {
      setOrders([]);
    } finally {
      setOrdersLoading(false);
    }
  }, []);

  // 三状态医嘱派生列表
  const activeOrders = orders.filter((o) => o.status === 'ACTIVE');
  const checkedOrders = orders.filter((o) => o.status === 'CHECKED');
  const executedOrders = orders.filter((o) => o.status === 'EXECUTED');
  const historyOrders = orders.filter((o) => o.status === 'STOPPED' || o.status === 'CANCELLED' || o.status === 'DRAFT');
  const visibleOrders =
    orderTab === 'ACTIVE' ? activeOrders :
    orderTab === 'CHECKED' ? checkedOrders :
    orderTab === 'EXECUTED' ? executedOrders :
    historyOrders;

  const loadNursing = useCallback(async (admId: number) => {
    setNursingLoading(true);
    try {
      setNursing(await listNursingByAdmission(admId));
    } catch {
      setNursing([]);
    } finally {
      setNursingLoading(false);
    }
  }, []);

  useEffect(() => {
    loadPatients();
    loadOrders();
  }, [loadPatients, loadOrders]);

  const selectPatient = (adm: InpatientAdmission) => {
    setSelected(adm);
    loadNursing(adm.id);
    setActiveTab('nursing');
  };

  const goToNursing = (o: InpatientOrder) => {
    const adm: InpatientAdmission = {
      id: o.admissionId,
      admissionNo: '',
      patientId: o.patientId,
      deptId: 0,
      doctorId: o.doctorId,
      bedId: null,
      admissionTime: '',
      admissionDiagnosis: '',
      deposit: 0,
      status: 'ADMITTED',
      patientName: o.patientName,
      doctorName: o.doctorName,
    };
    selectPatient(adm);
  };

  const onStop = (order: InpatientOrder) => {
    let reason = '';
    Modal.confirm({
      title: '停止该医嘱？',
      content: (
        <div>
          <div style={{ marginBottom: 8 }}>{order.content}（{order.orderNo}）</div>
          <textarea
            placeholder="请填写停止原因（可选）"
            rows={2}
            style={{ width: '100%', resize: 'vertical' }}
            onChange={(e) => (reason = e.target.value)}
          />
        </div>
      ),
      okText: '确认停止',
      onOk: async () => {
        setBusyId(order.id);
        try {
          await stopOrder(order.id, reason.trim() || undefined);
          message.success('医嘱已停止');
          loadOrders();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '停止失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const onCancel = (order: InpatientOrder) => {
    let reason = '';
    Modal.confirm({
      title: '作废该医嘱？',
      content: (
        <div>
          <div style={{ marginBottom: 8 }}>{order.content}（{order.orderNo}）</div>
          <textarea
            placeholder="请填写作废原因（可选）"
            rows={2}
            style={{ width: '100%', resize: 'vertical' }}
            onChange={(e) => (reason = e.target.value)}
          />
        </div>
      ),
      okText: '确认作废',
      okButtonProps: { danger: true },
      onOk: async () => {
        setBusyId(order.id);
        try {
          await cancelOrder(order.id, reason.trim() || undefined);
          message.success('医嘱已作废');
          loadOrders();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '作废失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  // ---------- 医嘱执行流程 handler ----------

  const onCheck = (order: InpatientOrder) => {
    Modal.confirm({
      title: '校对医嘱？',
      content: `医嘱 ${order.orderNo}：${order.content}，确认无误后签字进入待执行队列。`,
      okText: '确认校对',
      onOk: async () => {
        setBusyId(order.id);
        try {
          await checkOrder(order.id);
          message.success('医嘱已校对（CHECKED）');
          loadOrders();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '校对失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const onExecute = (order: InpatientOrder) => {
    Modal.confirm({
      title: '执行医嘱？',
      content: `医嘱 ${order.orderNo}：${order.content}，执行后状态变为 EXECUTED。`,
      okText: '确认执行',
      onOk: async () => {
        setBusyId(order.id);
        try {
          await executeOrder(order.id);
          message.success('医嘱已执行（EXECUTED）');
          loadOrders();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '执行失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const onUndoCheck = async (order: InpatientOrder) => {
    try {
      await undoCheckOrder(order.id);
      message.success('已撤销校对（回到 ACTIVE）');
      loadOrders();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '操作失败');
    }
  };

  const onUndoExecute = async (order: InpatientOrder) => {
    try {
      await undoExecuteOrder(order.id);
      message.success('已撤销执行（回到 CHECKED）');
      loadOrders();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '操作失败');
    }
  };

  const onOpenNurseModal = () => {
    if (!selected) return;
    nurseForm.resetFields();
    nurseForm.setFieldsValue({ consciousness: '清醒' });
    setNurseModalOpen(true);
  };

  const onSaveNursing = async () => {
    if (!selected) return;
    try {
      const values = await nurseForm.validateFields();
      setNurseSaving(true);
      const rec = await createNursingRecord({
        admissionId: selected.id,
        patientId: selected.patientId,
        ...values,
      });
      message.success(`护理记录已保存：${fmt(rec.recordTime)}`);
      setNurseModalOpen(false);
      loadNursing(selected.id);
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '保存失败');
    } finally {
      setNurseSaving(false);
    }
  };

  const statusColor: Record<string, string> = {
    DRAFT: 'gold',
    ACTIVE: 'blue',
    CHECKED: 'orange',
    EXECUTED: 'green',
    STOPPED: 'default',
    CANCELLED: 'red',
  };
  const statusText: Record<string, string> = {
    DRAFT: '草稿',
    ACTIVE: '待校对',
    CHECKED: '已校对',
    EXECUTED: '已执行',
    STOPPED: '已停止',
    CANCELLED: '已作废',
  };

  const orderColumns = [
    { title: '医嘱号', dataIndex: 'orderNo', key: 'no' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    {
      title: '类型',
      dataIndex: 'orderType',
      key: 'type',
      render: (t: string) => <Tag>{orderTypeText[t] ?? t}</Tag>,
    },
    {
      title: '类别',
      dataIndex: 'category',
      key: 'cat',
      render: (c: OrderCategory) => <Tag color={categoryColor[c]}>{categoryText[c]}</Tag>,
    },
    { title: '内容', dataIndex: 'content', key: 'content', ellipsis: true },
    {
      title: '用法用量',
      key: 'usage',
      render: (_: unknown, o: InpatientOrder) =>
        o.category === 'DRUG'
          ? `${o.usage ?? '-'} / ${o.dosage ?? '-'} / ${o.frequency ?? '-'} / ${o.days ?? '-'}天`
          : '-',
    },
    { title: '医生', dataIndex: 'doctorName', key: 'doctor', render: (v?: string) => v ?? '-' },
    { title: '开立时间', dataIndex: 'startTime', key: 'start', render: (v: string) => fmt(v) },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      render: (s: string, o: InpatientOrder) => (
        <Space direction="vertical" size={0}>
          <Tag color={statusColor[s]}>{statusText[s] ?? s}</Tag>
          {o.status === 'CHECKED' && o.checkedByName && (
            <span style={{ fontSize: 11, color: '#888' }}>校对: {o.checkedByName}</span>
          )}
          {o.status === 'EXECUTED' && o.executedByName && (
            <span style={{ fontSize: 11, color: '#888' }}>执行: {o.executedByName}</span>
          )}
          {o.status === 'STOPPED' && o.stopReason && (
            <span style={{ fontSize: 11, color: '#888' }}>停止: {o.stopReason}</span>
          )}
          {o.status === 'CANCELLED' && o.cancelReason && (
            <span style={{ fontSize: 11, color: '#888' }}>作废: {o.cancelReason}</span>
          )}
        </Space>
      ),
    },
    {
      title: '操作',
      key: 'action',
      render: (_: unknown, o: InpatientOrder) => (
        <Space size={4}>
          {o.status === 'ACTIVE' && (
            <>
              <Button size="small" type="primary" loading={busyId === o.id} onClick={() => onCheck(o)}>
                校对
              </Button>
              <Button size="small" icon={<StopOutlined />} onClick={() => onStop(o)}>停止</Button>
              <Button size="small" danger onClick={() => onCancel(o)}>取消</Button>
            </>
          )}
          {o.status === 'CHECKED' && (
            <>
              <Button size="small" type="primary" loading={busyId === o.id} onClick={() => onExecute(o)}>
                执行
              </Button>
              <Button size="small" onClick={() => onUndoCheck(o)}>撤销校对</Button>
              <Button size="small" icon={<StopOutlined />} onClick={() => onStop(o)}>停止</Button>
              <Button size="small" danger onClick={() => onCancel(o)}>作废</Button>
            </>
          )}
          {o.status === 'EXECUTED' && (
            <Button size="small" onClick={() => onUndoExecute(o)}>撤销执行</Button>
          )}
          {(o.status === 'STOPPED' || o.status === 'CANCELLED') && (
            <Button size="small" disabled>不可操作</Button>
          )}
        </Space>
      ),
    },
  ];

  const latestNursing = nursing[0];
  const latestMews = latestNursing ? mewsScore(latestNursing) : 0;
  const risk = mewsRisk(latestMews);

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        护士工作站
      </Title>

      <Tabs
        activeKey={activeTab}
        onChange={(k) => setActiveTab(k as typeof activeTab)}
        items={[
          {
            key: 'orders',
            label: `医嘱执行（${activeOrders.length + checkedOrders.length + executedOrders.length}）`,
            children: (
              <Card
                size="small"
                title={<Space><ThunderboltOutlined /> 住院医嘱执行流程</Space>}
                extra={<Button icon={<ReloadOutlined />} onClick={loadOrders} loading={ordersLoading}>刷新</Button>}
              >
                <Tabs
                  size="small"
                  activeKey={orderTab}
                  onChange={(k) => setOrderTab(k as typeof orderTab)}
                  items={[
                    {
                      key: 'ACTIVE',
                      label: `① 待校对（${activeOrders.length}）`,
                    },
                    {
                      key: 'CHECKED',
                      label: `② 已校对·待执行（${checkedOrders.length}）`,
                    },
                    {
                      key: 'EXECUTED',
                      label: `③ 已执行（${executedOrders.length}）`,
                    },
                    {
                      key: 'HISTORY',
                      label: `④ 历史医嘱（${historyOrders.length}）`,
                    },
                  ]}
                  style={{ marginBottom: 8 }}
                />
                <Table
                  rowKey="id"
                  size="small"
                  loading={ordersLoading}
                  dataSource={visibleOrders}
                  pagination={false}
                  columns={orderColumns}
                  scroll={{ x: 1200 }}
                  locale={{ emptyText: '暂无医嘱' }}
                />
              </Card>
            ),
          },
          {
            key: 'nursing',
            label: '护理记录',
            children: (
              <Row gutter={16}>
                <Col xs={24} md={6}>
                  <Card title="管床患者" size="small">
                    {loading ? (
                      <div style={{ textAlign: 'center', padding: 16 }}><Spin /></div>
                    ) : (
                      patients.map((p) => (
                        <Button
                          key={p.id}
                          block
                          style={{
                            marginBottom: 8,
                            textAlign: 'left',
                            background: selected?.id === p.id ? '#e6f7ff' : undefined,
                          }}
                          onClick={() => selectPatient(p)}
                        >
                          <Space direction="vertical" size={0}>
                            <Text strong>{p.patientName ?? `患者#${p.patientId}`}</Text>
                            <Text type="secondary" style={{ fontSize: 12 }}>{p.bedNo} · {p.admissionDiagnosis}</Text>
                          </Space>
                        </Button>
                      ))
                    )}
                  </Card>
                </Col>
                <Col xs={24} md={18}>
                  {selected ? (
                    <>
                      <Card
                        size="small"
                        title={`患者 ${selected.patientName ?? '-'} · ${selected.bedNo}`}
                        extra={<Button type="primary" icon={<FormOutlined />} onClick={onOpenNurseModal}>录入护理记录</Button>}
                      >
                        <Descriptions size="small" column={3} bordered>
                          <Descriptions.Item label="住院号">{selected.admissionNo}</Descriptions.Item>
                          <Descriptions.Item label="入院诊断">{selected.admissionDiagnosis}</Descriptions.Item>
                          <Descriptions.Item label="主管医生">{selected.doctorName ?? '-'}</Descriptions.Item>
                        </Descriptions>
                      </Card>

                      <Card title="MEWS 早期预警（最近记录）" size="small" style={{ marginTop: 16 }}>
                        {latestNursing ? (
                          <Row gutter={16}>
                            <Col span={4}>
                              <Statistic title="MEWS 评分" value={latestMews} />
                            </Col>
                            <Col span={4}>
                              <div style={{ paddingTop: 20 }}>
                                <Tag color={risk.color} style={{ fontSize: 14, padding: '4px 12px' }}>{risk.text}</Tag>
                              </div>
                            </Col>
                            <Col span={4}><Statistic title="体温" value={latestNursing.temperature ?? '-'} suffix="℃" /></Col>
                            <Col span={4}><Statistic title="脉搏" value={latestNursing.pulse ?? '-'} suffix="bpm" /></Col>
                            <Col span={4}><Statistic title="血压" value={`${latestNursing.systolic ?? '-'}/${latestNursing.diastolic ?? '-'}`} suffix="mmHg" /></Col>
                            <Col span={4}><Statistic title="SpO2" value={latestNursing.spo2 ?? '-'} suffix="%" /></Col>
                          </Row>
                        ) : (
                          <Alert type="info" message="暂无护理记录，请先录入生命体征以触发 AI 风险预警。" />
                        )}
                        {latestMews >= 5 && (
                          <Alert
                            style={{ marginTop: 12 }}
                            type="error"
                            showIcon
                            message="⚠ 病情恶化预警：MEWS ≥ 5，建议立即通知主管医生评估"
                          />
                        )}
                      </Card>

                      <Card title="护理记录列表" size="small" style={{ marginTop: 16 }}>
                        <Table
                          rowKey="id"
                          size="small"
                          loading={nursingLoading}
                          dataSource={nursing}
                          pagination={false}
                          scroll={{ x: 900 }}
                          columns={[
                            { title: '记录时间', dataIndex: 'recordTime', key: 'time', render: (v: string) => fmt(v), width: 140 },
                            { title: '护士', dataIndex: 'nurseName', key: 'nurse', render: (v?: string) => v ?? '-', width: 80 },
                            { title: 'T', dataIndex: 'temperature', key: 't', render: (v?: number) => v ?? '-', width: 60 },
                            { title: 'P', dataIndex: 'pulse', key: 'p', render: (v?: number) => v ?? '-', width: 60 },
                            { title: 'R', dataIndex: 'respiration', key: 'r', render: (v?: number) => v ?? '-', width: 60 },
                            { title: 'BP', key: 'bp', render: (_: unknown, r: NursingRecord) => `${r.systolic ?? '-'}/${r.diastolic ?? '-'}`, width: 80 },
                            { title: 'SpO2', dataIndex: 'spo2', key: 'spo2', render: (v?: number) => (v != null ? `${v}%` : '-'), width: 60 },
                            { title: '意识', dataIndex: 'consciousness', key: 'cs', render: (v?: string) => v ?? '-', width: 80 },
                            { title: '措施', dataIndex: 'nursingMeasures', key: 'm', ellipsis: true },
                            { title: 'MEWS', key: 'mews', render: (_: unknown, r: NursingRecord) => {
                              const sc = mewsScore(r);
                              const rk = mewsRisk(sc);
                              return <Tag color={rk.color}>{sc} · {rk.text}</Tag>;
                            }, width: 100 },
                          ]}
                        />
                      </Card>
                    </>
                  ) : (
                    <Card size="small">
                      <Alert type="info" message="请从左侧选择在院患者查看护理记录。" />
                    </Card>
                  )}
                </Col>
              </Row>
            ),
          },
        ]}
      />

      {/* 录入护理记录弹窗 */}
      <Modal
        title={`护理记录 · ${selected?.patientName ?? ''}`}
        open={nurseModalOpen}
        width={720}
        okText="保存记录"
        cancelText="取消"
        confirmLoading={nurseSaving}
        onOk={onSaveNursing}
        onCancel={() => setNurseModalOpen(false)}
        forceRender
      >
        <Form form={nurseForm} layout="vertical" size="small">
          <Row gutter={12}>
            <Col span={6}>
              <Form.Item name="temperature" label="体温 (℃)">
                <InputNumber min={30} max={45} step={0.1} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="pulse" label="脉搏 (bpm)">
                <InputNumber min={20} max={240} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="respiration" label="呼吸 (次/分)">
                <InputNumber min={5} max={60} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="spo2" label="血氧 (%)">
                <InputNumber min={50} max={100} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="systolic" label="收缩压 (mmHg)">
                <InputNumber min={40} max={260} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="diastolic" label="舒张压 (mmHg)">
                <InputNumber min={30} max={180} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="painScore" label="疼痛评分 (0-10)">
                <InputNumber min={0} max={10} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={6}>
              <Form.Item name="consciousness" label="意识">
                <Input placeholder="清醒/嗜睡/昏睡/浅昏迷/深昏迷" />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item name="nursingMeasures" label="护理措施">
            <Input.TextArea rows={2} placeholder="如：监测血压q8h、用药指导、翻身拍背等" />
          </Form.Item>
          <Form.Item name="notes" label="备注">
            <Input.TextArea rows={2} placeholder="特殊情况记录，如切口渗液、患者主诉等" />
          </Form.Item>
        </Form>
        <Paragraph type="secondary" style={{ fontSize: 12 }}>
          保存后系统自动计算 MEWS 评分；评分 ≥ 5 触发病情恶化预警，提示通知主管医生。
        </Paragraph>
      </Modal>
    </div>
  );
}
