import {
  BulbOutlined,
  CheckCircleOutlined,
  MedicineBoxOutlined,
  RobotOutlined,
  SafetyCertificateOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons';
import {
  Button,
  Card,
  Col,
  Descriptions,
  Empty,
  Input,
  List,
  message,
  Modal,
  Row,
  Segmented,
  Space,
  Spin,
  Statistic,
  Steps,
  Table,
  Tabs,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  applyTemplate,
  dispensePrescription,
  flowPrescriptions,
  listAllSessions,
  listTemplates,
  markPaid,
  recommendDrugs,
  reviewPrescription,
  startDispensing,
  submitPrescription,
} from '../api/ih';
import type {
  ConsultSession,
  Drug,
  Prescription,
  PrescriptionItem,
  PrescriptionStatus,
  PrescriptionTemplate,
} from '../api/types';

const { Title, Text, Paragraph } = Typography;

// ========== 状态元数据 ==========

const RX_STATUS_META: Record<PrescriptionStatus, { color: string; text: string }> = {
  CREATED: { color: 'default', text: '已开具' },
  SUBMITTED: { color: 'blue', text: '已提交' },
  PAID: { color: 'cyan', text: '已缴费' },
  REVIEWED: { color: 'geekblue', text: '已审核' },
  DISPENSING: { color: 'orange', text: '发药中' },
  DISPENSED: { color: 'green', text: '已发药' },
  CANCELLED: { color: 'default', text: '已作废' },
};

const SESSION_STATUS_META: Record<string, { color: string; text: string }> = {
  PENDING: { color: 'blue', text: '待接诊' },
  IN_PROGRESS: { color: 'orange', text: '接诊中' },
  COMPLETED: { color: 'green', text: '已完成' },
  CANCELLED: { color: 'default', text: '已取消' },
};

/** 流转顺序 */
const FLOW_ORDER: PrescriptionStatus[] = [
  'CREATED',
  'SUBMITTED',
  'PAID',
  'REVIEWED',
  'DISPENSING',
  'DISPENSED',
];

/** 解析模板 itemsJson 为药品列表 */
function parseTemplateItems(tpl: PrescriptionTemplate): PrescriptionItem[] {
  if (!tpl.itemsJson) return [];
  try {
    return JSON.parse(tpl.itemsJson) as PrescriptionItem[];
  } catch {
    return [];
  }
}

/** 模板分类中文名 */
const CATEGORY_TEXT: Record<string, string> = {
  CHRONIC_HYPERTENSION: '高血压',
  CHRONIC_DIABETES: '糖尿病',
  COMMON_RESP: '呼吸科',
  COMMON_DIGEST: '消化科',
};

// ========== 页面 ==========

export default function InternetHospital() {
  const [sessions, setSessions] = useState<ConsultSession[]>([]);
  const [templates, setTemplates] = useState<PrescriptionTemplate[]>([]);
  const [rxList, setRxList] = useState<Prescription[]>([]);
  const [loading, setLoading] = useState(true);
  const [aiDiagnosis, setAiDiagnosis] = useState('');
  const [aiDrugs, setAiDrugs] = useState<Drug[]>([]);
  const [aiLoading, setAiLoading] = useState(false);
  const [applyTpl, setApplyTpl] = useState<PrescriptionTemplate | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [s, t, r] = await Promise.all([
        listAllSessions(),
        listTemplates(),
        flowPrescriptions(),
      ]);
      setSessions(s);
      setTemplates(t);
      setRxList(r);
    } catch (e) {
      message.error((e as Error).message || '加载失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const activeRx = useMemo(() => rxList.filter((r) => r.status !== 'CANCELLED'), [rxList]);

  const stats = useMemo(() => {
    const pending = sessions.filter((s) => s.status === 'PENDING').length;
    const inProgress = sessions.filter((s) => s.status === 'IN_PROGRESS').length;
    const inFlow = rxList.filter((r) => !['DISPENSED', 'CANCELLED'].includes(r.status)).length;
    const done = rxList.filter((r) => r.status === 'DISPENSED').length;
    return { pending, inProgress, inFlow, done };
  }, [sessions, rxList]);

  // ========== 处方流转操作 ==========

  const advanceRx = useCallback(
    async (rx: Prescription) => {
      try {
        if (rx.status === 'SUBMITTED') {
          await markPaid(rx.id);
          message.success('已标记为「已缴费」');
        } else if (rx.status === 'PAID') {
          await reviewPrescription(rx.id, { reviewer: '王药师', notes: '[]' });
          message.success('药师审核通过');
        } else if (rx.status === 'REVIEWED') {
          await startDispensing(rx.id);
          message.success('已开始发药');
        } else if (rx.status === 'DISPENSING') {
          await dispensePrescription(rx.id);
          message.success('发药完成，处方流转闭环');
        } else if (rx.status === 'CREATED') {
          await submitPrescription(rx.id);
          message.success('电子处方已提交');
        }
        loadAll();
      } catch (e) {
        message.error((e as Error).message || '操作失败');
      }
    },
    [loadAll],
  );

  const onApplyTemplate = useCallback(
    async (tpl: PrescriptionTemplate) => {
      const targets = rxList.filter((r) => r.status === 'CREATED');
      if (targets.length === 0) {
        message.warning('没有「已开具」状态的处方可应用模板');
        return;
      }
      setApplyTpl(tpl);
    },
    [rxList],
  );

  const confirmApply = useCallback(
    async (rxId: number) => {
      if (!applyTpl) return;
      try {
        await applyTemplate(applyTpl.id, rxId);
        message.success(`模板「${applyTpl.name}」已应用`);
        setApplyTpl(null);
        loadAll();
      } catch (e) {
        message.error((e as Error).message || '应用失败');
      }
    },
    [applyTpl, loadAll],
  );

  const runAi = useCallback(async () => {
    if (!aiDiagnosis.trim()) {
      message.warning('请输入临床诊断');
      return;
    }
    setAiLoading(true);
    try {
      const drugs = await recommendDrugs(aiDiagnosis.trim());
      setAiDrugs(drugs);
      if (drugs.length === 0) message.info('未匹配到推荐药品');
    } catch (e) {
      message.error((e as Error).message || 'AI 推荐失败');
    } finally {
      setAiLoading(false);
    }
  }, [aiDiagnosis]);

  // ========== 表格列 ==========

  const sessionColumns = [
    {
      title: '会话号',
      dataIndex: 'sessionNo',
      width: 180,
    },
    {
      title: '主诉',
      dataIndex: 'chiefComplaint',
      ellipsis: true,
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 100,
      render: (s: string) => {
        const m = SESSION_STATUS_META[s] ?? { color: 'default', text: s };
        return <Tag color={m.color}>{m.text}</Tag>;
      },
    },
    {
      title: '症状描述',
      dataIndex: 'symptoms',
      ellipsis: true,
    },
    {
      title: '诊断/建议',
      key: 'diag',
      ellipsis: true,
      render: (_: unknown, r: ConsultSession) =>
        r.diagnosis ? `${r.diagnosis}${r.treatmentPlan ? ' · ' + r.treatmentPlan : ''}` : '-',
    },
  ];

  const rxColumns = [
    {
      title: '处方号',
      dataIndex: 'prescriptionNo',
      width: 200,
      render: (v: string, r: Prescription) => (
        <Space>
          <Text code>{v}</Text>
          {r.isOnline && <Tag color="purple">互联网</Tag>}
        </Space>
      ),
    },
    {
      title: '患者',
      dataIndex: 'patientName',
      width: 90,
      render: (v: string) => v || '-',
    },
    {
      title: '诊断',
      dataIndex: 'diagnosis',
      ellipsis: true,
    },
    {
      title: '药品',
      key: 'drugs',
      render: (_: unknown, r: Prescription) => (
        <Space wrap size={4}>
          {(r.items ?? []).map((it, i) => (
            <Tag key={i} color="blue">{it.drugName}×{it.quantity}</Tag>
          ))}
        </Space>
      ),
    },
    {
      title: '金额',
      dataIndex: 'totalAmount',
      width: 90,
      render: (v: number) => `¥${(v ?? 0).toFixed(2)}`,
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 100,
      render: (s: PrescriptionStatus) => {
        const m = RX_STATUS_META[s];
        return <Tag color={m.color}>{m.text}</Tag>;
      },
    },
    {
      title: '操作',
      key: 'action',
      width: 130,
      render: (_: unknown, r: Prescription) => {
        if (r.status === 'SUBMITTED') return <Button size="small" onClick={() => advanceRx(r)}>确认缴费</Button>;
        if (r.status === 'PAID') return <Button size="small" onClick={() => advanceRx(r)}>药师审核</Button>;
        if (r.status === 'REVIEWED') return <Button size="small" onClick={() => advanceRx(r)}>开始发药</Button>;
        if (r.status === 'DISPENSING') return <Button size="small" type="primary" onClick={() => advanceRx(r)}>完成发药</Button>;
        if (r.status === 'CREATED') return <Button size="small" onClick={() => advanceRx(r)}>提交处方</Button>;
        return null;
      },
    },
  ];

  // ========== Tab 内容 ==========

  const consultTab = (
    <Table
      rowKey="id"
      columns={sessionColumns}
      dataSource={sessions}
      pagination={false}
      locale={{ emptyText: <Empty description="暂无问诊会话" /> }}
      expandable={{
        expandedRowRender: (r) => (
          <Descriptions column={2} size="small" bordered>
            <Descriptions.Item label="主诉" span={2}>{r.chiefComplaint}</Descriptions.Item>
            <Descriptions.Item label="症状描述" span={2}>{r.symptoms || '-'}</Descriptions.Item>
            <Descriptions.Item label="诊断">{r.diagnosis || '-'}</Descriptions.Item>
            <Descriptions.Item label="治疗建议">{r.treatmentPlan || '-'}</Descriptions.Item>
          </Descriptions>
        ),
      }}
    />
  );

  const flowTab = (
    <Space direction="vertical" style={{ width: '100%' }} size={16}>
      <Card size="small">
        <Steps
          size="small"
          current={FLOW_ORDER.length - 1}
          items={FLOW_ORDER.map((s) => ({ title: RX_STATUS_META[s].text }))}
          responsive
        />
      </Card>
      <Table
        rowKey="id"
        columns={rxColumns}
        dataSource={rxList}
        pagination={false}
        locale={{ emptyText: <Empty description="暂无电子处方" /> }}
        expandable={{
          expandedRowRender: (r) => (
            <Descriptions column={2} size="small" bordered>
              <Descriptions.Item label="处方号">{r.prescriptionNo}</Descriptions.Item>
              <Descriptions.Item label="金额">¥{(r.totalAmount ?? 0).toFixed(2)}</Descriptions.Item>
              <Descriptions.Item label="诊断" span={2}>{r.diagnosis || '-'}</Descriptions.Item>
              {(r.items ?? []).map((it, i) => (
                <Descriptions.Item key={i} label={it.drugName}>
                  {it.dosage ?? '-'} {it.frequency ?? '-'} × {it.quantity}（¥{it.amount?.toFixed(2)}）
                </Descriptions.Item>
              ))}
            </Descriptions>
          ),
        }}
      />
    </Space>
  );

  const templateTab = (
    <List
      grid={{ gutter: 16, xs: 1, sm: 2, lg: 3 }}
      dataSource={templates}
      renderItem={(tpl) => (
        <List.Item>
          <Card
            size="small"
            title={
              <Space>
                <MedicineBoxOutlined />
                {tpl.name}
              </Space>
            }
            extra={
              <Tag color={tpl.category?.startsWith('CHRONIC') ? 'volcano' : 'blue'}>
                {CATEGORY_TEXT[tpl.category ?? ''] ?? tpl.category}
              </Tag>
            }
          >
            <Paragraph type="secondary" ellipsis={{ rows: 1 }}>
              {tpl.applicableDisease}
            </Paragraph>
            <Space direction="vertical" size={4} style={{ width: '100%' }}>
              {parseTemplateItems(tpl).map((it, i) => (
                <Tag key={i} style={{ marginInlineEnd: 0 }}>
                  {it.drugName} · {it.dosage} {it.frequency}
                </Tag>
              ))}
            </Space>
            <Row justify="space-between" align="middle" style={{ marginTop: 12 }}>
              <Text type="secondary">已使用 {tpl.usageCount ?? 0} 次</Text>
              <Button size="small" type="primary" ghost onClick={() => onApplyTemplate(tpl)}>
                应用到处方
              </Button>
            </Row>
          </Card>
        </List.Item>
      )}
    />
  );

  const aiTab = (
    <Row gutter={16}>
      <Col span={10}>
        <Card title={<Space><RobotOutlined />AI 辅助开方</Space>} size="small">
          <Space direction="vertical" style={{ width: '100%' }} size={12}>
            <Input.TextArea
              value={aiDiagnosis}
              onChange={(e) => setAiDiagnosis(e.target.value)}
              placeholder="输入临床诊断，如：高血压 / 糖尿病 / 感冒 / 胃炎 / 支气管炎"
              rows={3}
            />
            <Space>
              <Button type="primary" loading={aiLoading} onClick={runAi}>
                智能推荐
              </Button>
              <Button onClick={() => { setAiDiagnosis(''); setAiDrugs([]); }}>清空</Button>
            </Space>
            <Text type="secondary">根据诊断关键词匹配常用药品，仅供演示。</Text>
          </Space>
        </Card>
      </Col>
      <Col span={14}>
        <Card title="推荐药品" size="small">
          {aiLoading ? (
            <Spin />
          ) : aiDrugs.length === 0 ? (
            <Empty description="输入诊断后点击「智能推荐」" />
          ) : (
            <List
              size="small"
              dataSource={aiDrugs}
              renderItem={(d) => (
                <List.Item
                  actions={[
                    <Tag key="price" color="green">¥{d.price.toFixed(2)}</Tag>,
                    d.prescriptionRequired ? <Tag key="rx" color="orange">Rx</Tag> : <Tag key="otc" color="cyan">OTC</Tag>,
                  ]}
                >
                  <List.Item.Meta
                    title={d.name}
                    description={`${d.spec ?? ''} · 库存 ${d.stock}`}
                  />
                </List.Item>
              )}
            />
          )}
        </Card>
      </Col>
    </Row>
  );

  return (
    <div>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}>
          <Card>
            <Statistic title="待接诊" value={stats.pending} prefix={<ThunderboltOutlined />} valueStyle={{ color: '#1677ff' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="接诊中" value={stats.inProgress} prefix={<CheckCircleOutlined />} valueStyle={{ color: '#fa8c16' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="处方流转中" value={stats.inFlow} prefix={<SafetyCertificateOutlined />} valueStyle={{ color: '#13c2c2' }} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="已完成发药" value={stats.done} prefix={<BulbOutlined />} valueStyle={{ color: '#52c41a' }} />
          </Card>
        </Col>
      </Row>

      <Spin spinning={loading}>
        <Tabs
          defaultActiveKey="flow"
          items={[
            { key: 'consult', label: '📋 线上问诊', children: consultTab },
            { key: 'flow', label: '💊 处方流转', children: flowTab },
            { key: 'template', label: '📑 处方模板库', children: templateTab },
            { key: 'ai', label: '🤖 AI 辅助开方', children: aiTab },
          ]}
        />
      </Spin>

      <Modal
        open={!!applyTpl}
        title={`应用模板「${applyTpl?.name}」`}
        onCancel={() => setApplyTpl(null)}
        footer={null}
      >
        <Paragraph type="secondary">选择要应用到哪张「已开具」状态的处方：</Paragraph>
        <List
          size="small"
          dataSource={rxList.filter((r) => r.status === 'CREATED')}
          locale={{ emptyText: '无可用处方' }}
          renderItem={(r) => (
            <List.Item
              actions={[<Button key="ok" size="small" type="primary" onClick={() => confirmApply(r.id)}>应用</Button>]}
            >
              <List.Item.Meta
                title={r.prescriptionNo}
                description={`${r.patientName ?? '-'} · ${r.diagnosis ?? '-'}`}
              />
            </List.Item>
          )}
        />
      </Modal>
    </div>
  );
}
