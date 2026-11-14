import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Divider,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Segmented,
  Select,
  Space,
  Statistic,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import type {
  Supply,
  SupplyInventory,
  SupplyRequisition,
  SupplyRequisitionItem,
} from '../api/supply';
import {
  approveRequisition,
  createRequisition,
  inboundSupply,
  issueRequisition,
  listInventory,
  listRequisitions,
  listSupplies,
  lowStock,
  rejectRequisition,
  saveSupply,
  totalStock,
} from '../api/supply';

const { Title } = Typography;

const statusColor: Record<string, string> = {
  REQUESTED: 'blue', APPROVED: 'orange', ISSUED: 'green', REJECTED: 'red',
};
const statusText: Record<string, string> = {
  REQUESTED: '待审批', APPROVED: '已审批待出库', ISSUED: '已完成', REJECTED: '已驳回',
};

/** 物资耗材 SPD：字典 / 批次库存 / 入库 / 科室申领 / 审批出库 / 库存预警。 */
export default function SupplyManagement() {
  const [tab, setTab] = useState<'dict' | 'inventory' | 'requisition'>('dict');
  const [supplies, setSupplies] = useState<Supply[]>([]);
  const [inventory, setInventory] = useState<SupplyInventory[]>([]);
  const [requisitions, setRequisitions] = useState<SupplyRequisition[]>([]);
  const [low, setLow] = useState<Supply[]>([]);
  const [loading, setLoading] = useState(false);
  const [inboundOpen, setInboundOpen] = useState(false);
  const [supplyOpen, setSupplyOpen] = useState(false);
  const [reqOpen, setReqOpen] = useState(false);
  const [inboundForm] = Form.useForm();
  const [supplyForm] = Form.useForm();
  const [reqForm] = Form.useForm();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [s, inv, req, ls] = await Promise.all([
        listSupplies().catch(() => [] as Supply[]),
        listInventory().catch(() => [] as SupplyInventory[]),
        listRequisitions().catch(() => [] as SupplyRequisition[]),
        lowStock().catch(() => [] as Supply[]),
      ]);
      setSupplies(s);
      setInventory(inv);
      setRequisitions(req);
      setLow(ls);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void load(); }, [load]);

  // ---------- 耗材字典 ----------
  const onSaveSupply = async () => {
    try {
      const v = await supplyForm.validateFields();
      await saveSupply(v);
      message.success('已保存');
      supplyForm.resetFields();
      setSupplyOpen(false);
      await load();
    } catch (e) { void e; }
  };

  // ---------- 入库 ----------
  const onInbound = async () => {
    try {
      const v = await inboundForm.validateFields();
      await inboundSupply(v);
      message.success('入库成功');
      inboundForm.resetFields();
      setInboundOpen(false);
      await load();
    } catch (e) { void e; }
  };

  // ---------- 申领 ----------
  const onSubmitRequisition = async () => {
    try {
      const v = await reqForm.validateFields();
      const items: SupplyRequisitionItem[] = (v.items ?? []).map(
        (it: SupplyRequisitionItem) => ({ supplyId: it.supplyId, quantity: it.quantity }),
      );
      if (items.length === 0) { message.error('至少选择一个耗材'); return; }
      await createRequisition({ ...v, items });
      message.success('已提交申领');
      reqForm.resetFields();
      setReqOpen(false);
      await load();
    } catch (e) { void e; }
  };

  // ---------- 审批/驳回/出库 ----------
  const onApprove = async (id: number) => {
    await approveRequisition(id); message.success('已审批'); await load();
  };
  const onReject = async (id: number) => {
    const reason = window.prompt('驳回原因？', '');
    if (reason !== null) { await rejectRequisition(id, reason); message.success('已驳回'); await load(); }
  };
  const onIssue = async (id: number) => {
    try { await issueRequisition(id); message.success('已出库（库存已扣减）'); await load(); }
    catch (e) { message.error(e instanceof Error ? e.message : '出库失败'); }
  };

  const supplyColumns = [
    { title: '编码', dataIndex: 'code', key: 'code', width: 90 },
    { title: '名称', dataIndex: 'name', key: 'name', width: 180 },
    { title: '类别', dataIndex: 'category', key: 'cat', width: 90, render: (v?: string) => <Tag>{v ?? '-'}</Tag> },
    { title: '规格', dataIndex: 'spec', key: 'spec', width: 120 },
    { title: '单位', dataIndex: 'unit', key: 'u', width: 60 },
    { title: '单价', dataIndex: 'price', key: 'p', width: 90, render: (v?: number) => v != null ? `¥${v.toFixed(2)}` : '-' },
    { title: '厂家', dataIndex: 'manufacturer', key: 'm', width: 120 },
    { title: '位置', dataIndex: 'location', key: 'l', width: 90 },
    { title: '最小库存', dataIndex: 'minStock', key: 'ms', width: 90 },
    {
      title: '当前库存', key: 'stk', width: 100,
      render: (_: unknown, s: Supply) => <StockCell supply={s} />,
    },
  ];

  const invColumns = [
    { title: '耗材', dataIndex: 'supplyName', key: 'n', width: 180 },
    { title: '批次号', dataIndex: 'batchNo', key: 'b', width: 140 },
    { title: '有效期', dataIndex: 'expiryDate', key: 'e', width: 120, render: (v?: string) => v ?? '-' },
    { title: '当前库存', dataIndex: 'quantity', key: 'q', width: 100 },
    { title: '累计入库', dataIndex: 'totalIn', key: 'ti', width: 100 },
    { title: '入库单号', dataIndex: 'inboundNo', key: 'in', width: 160 },
  ];

  const reqColumns = [
    { title: '单号', dataIndex: 'reqNo', key: 'no', width: 180 },
    { title: '科室', dataIndex: 'deptName', key: 'd', width: 100 },
    { title: '申请人', dataIndex: 'applicantName', key: 'a', width: 100 },
    { title: '用途', dataIndex: 'purpose', key: 'p', width: 160 },
    { title: '金额', dataIndex: 'amount', key: 'amt', width: 100, render: (v?: number) => v != null ? `¥${v.toFixed(2)}` : '-' },
    {
      title: '状态', dataIndex: 'status', key: 's', width: 130,
      render: (v: string) => <Tag color={statusColor[v]}>{statusText[v] ?? v}</Tag>,
    },
    {
      title: '明细', key: 'items', width: 200,
      render: (_: unknown, r: SupplyRequisition) =>
        <div style={{ fontSize: 12 }}>
          {r.items?.slice(0, 3).map((i) => `${i.supplyName ?? '#' + i.supplyId} × ${i.quantity}`).join('；')}
          {r.items && r.items.length > 3 ? ` 等 ${r.items.length} 项` : ''}
        </div>,
    },
    { title: '申请时间', dataIndex: 'createdAt', key: 't', width: 170 },
    {
      title: '操作', key: 'act', width: 200,
      render: (_: unknown, r: SupplyRequisition) => (
        <Space size={4}>
          {r.status === 'REQUESTED' && (
            <>
              <Button size="small" type="primary" onClick={() => onApprove(r.id)}>审批</Button>
              <Button size="small" danger onClick={() => onReject(r.id)}>驳回</Button>
            </>
          )}
          {r.status === 'APPROVED' && (
            <Button size="small" type="primary" onClick={() => onIssue(r.id)}>出库</Button>
          )}
        </Space>
      ),
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>物资耗材 SPD 管理</Title>

      {low.length > 0 && (
        <Alert type="warning" showIcon closable style={{ marginBottom: 12 }}
          message={`⚠️ ${low.length} 种耗材库存低于最小值：${low.map((s) => s.name).join('、')}`} />
      )}

      <Segmented
        value={tab} onChange={(v) => setTab(v as typeof tab)}
        style={{ marginBottom: 12 }}
        options={[
          { value: 'dict', label: `① 耗材字典（${supplies.length}）` },
          { value: 'inventory', label: `② 批次库存（${inventory.length}）` },
          { value: 'requisition', label: `③ 科室申领（${requisitions.length}）` },
        ]}
      />

      {tab === 'dict' && (
        <Card size="small" title="耗材字典"
          extra={
            <Space>
              <Button size="small" onClick={() => { supplyForm.resetFields(); setSupplyOpen(true); }}>新增耗材</Button>
              <Button size="small" onClick={() => { setInboundOpen(true); void inboundForm.resetFields(); }}>入库</Button>
            </Space>
          }>
          <Table rowKey="id" size="small" loading={loading} dataSource={supplies}
            columns={supplyColumns} pagination={{ pageSize: 15 }} scroll={{ x: 1200 }} />
        </Card>
      )}

      {tab === 'inventory' && (
        <Card size="small" title="批次库存">
          <Row gutter={16} style={{ marginBottom: 12 }}>
            <Col xs={6}><Card size="small"><Statistic title="耗材种类" value={supplies.length} /></Card></Col>
            <Col xs={6}><Card size="small"><Statistic title="批次记录" value={inventory.length} /></Card></Col>
            <Col xs={6}><Card size="small"><Statistic title="低库存预警" value={low.length} valueStyle={{ color: low.length > 0 ? '#cf1322' : undefined }} /></Card></Col>
            <Col xs={6}><Card size="small"><Statistic title="待审批申领" value={requisitions.filter((r) => r.status === 'REQUESTED').length} /></Card></Col>
          </Row>
          <Table rowKey="id" size="small" loading={loading} dataSource={inventory}
            columns={invColumns} pagination={{ pageSize: 15 }} scroll={{ x: 1000 }} />
        </Card>
      )}

      {tab === 'requisition' && (
        <Card size="small" title="科室申领单"
          extra={
            <Space>
              <Button size="small" type="primary" onClick={() => { reqForm.resetFields(); setReqOpen(true); }}>发起申领</Button>
              <Button size="small" onClick={load}>刷新</Button>
            </Space>
          }>
          <Table rowKey="id" size="small" loading={loading} dataSource={requisitions}
            columns={reqColumns} pagination={{ pageSize: 10 }} scroll={{ x: 1400 }} />
        </Card>
      )}

      {/* 新增耗材 */}
      <Modal open={supplyOpen} title="新增耗材" okText="保存" cancelText="取消"
        onOk={onSaveSupply} onCancel={() => setSupplyOpen(false)} destroyOnClose>
        <Form form={supplyForm} layout="vertical">
          <Form.Item name="code" label="编码"><Input placeholder="自动生成或自定义" /></Form.Item>
          <Form.Item name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]}><Input /></Form.Item>
          <Row gutter={8}>
            <Col span={12}><Form.Item name="category" label="类别">
              <Select options={[
                '一次性耗材', '植入类', '试剂', '设备配件', '办公耗材',
              ].map((v) => ({ value: v, label: v }))} />
            </Form.Item></Col>
            <Col span={12}><Form.Item name="spec" label="规格"><Input /></Form.Item></Col>
            <Col span={8}><Form.Item name="unit" label="单位"><Input /></Form.Item></Col>
            <Col span={8}><Form.Item name="price" label="单价"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
            <Col span={8}><Form.Item name="minStock" label="最小库存"><InputNumber min={0} style={{ width: '100%' }} /></Form.Item></Col>
          </Row>
          <Form.Item name="manufacturer" label="厂家"><Input /></Form.Item>
          <Form.Item name="location" label="库位"><Input /></Form.Item>
        </Form>
      </Modal>

      {/* 入库 */}
      <Modal open={inboundOpen} title="耗材入库" okText="入库" cancelText="取消"
        onOk={onInbound} onCancel={() => setInboundOpen(false)} destroyOnClose>
        <Form form={inboundForm} layout="vertical">
          <Form.Item name="supplyId" label="耗材" rules={[{ required: true, message: '请选择耗材' }]}>
            <Select showSearch optionFilterProp="label"
              options={supplies.map((s) => ({ value: s.id, label: `${s.code} ${s.name}` }))} />
          </Form.Item>
          <Row gutter={8}>
            <Col span={12}><Form.Item name="quantity" label="入库数量" rules={[{ required: true }]}>
              <InputNumber min={1} style={{ width: '100%' }} /></Form.Item></Col>
            <Col span={12}><Form.Item name="batchNo" label="批次号（可自动生成）"><Input /></Form.Item></Col>
          </Row>
        </Form>
      </Modal>

      {/* 申领 */}
      <Modal open={reqOpen} title="科室发起申领" width={640} okText="提交" cancelText="取消"
        onOk={onSubmitRequisition} onCancel={() => setReqOpen(false)} destroyOnClose>
        <Form form={reqForm} layout="vertical">
          <Row gutter={8}>
            <Col span={12}><Form.Item name="deptName" label="科室" rules={[{ required: true }]}><Input /></Form.Item></Col>
            <Col span={12}><Form.Item name="applicantName" label="申请人" rules={[{ required: true }]}><Input /></Form.Item></Col>
          </Row>
          <Form.Item name="purpose" label="用途"><Input.TextArea rows={2} /></Form.Item>
          <Divider>耗材明细</Divider>
          <Form.List name="items">
            {(fields, { add, remove }) => (
              <>
                {fields.map((f) => (
                  <Row gutter={8} key={f.key} style={{ marginBottom: 8 }}>
                    <Col span={16}>
                      <Form.Item {...f} name={[f.name, 'supplyId']} rules={[{ required: true }]} noStyle>
                        <Select showSearch optionFilterProp="label" placeholder="选择耗材"
                          options={supplies.map((s) => ({ value: s.id, label: `${s.code} ${s.name} (${s.unit})` }))} />
                      </Form.Item>
                    </Col>
                    <Col span={6}>
                      <Form.Item {...f} name={[f.name, 'quantity']} rules={[{ required: true }]} noStyle>
                        <InputNumber min={1} placeholder="数量" style={{ width: '100%' }} />
                      </Form.Item>
                    </Col>
                    <Col span={2}><Button danger type="text" onClick={() => remove(f.name)}>×</Button></Col>
                  </Row>
                ))}
                <Button type="dashed" onClick={() => add()} block>+ 添加耗材</Button>
              </>
            )}
          </Form.List>
        </Form>
      </Modal>
    </div>
  );
}

/** 异步获取库存数 */
function StockCell({ supply }: { supply: Supply }) {
  const [stk, setStk] = useState<number | null>(null);
  useEffect(() => {
    void totalStock(supply.id).then((v) => setStk(v)).catch(() => setStk(null));
  }, [supply.id]);
  if (stk == null) return <span style={{ color: '#bbb' }}>-</span>;
  const low = supply.minStock != null && stk < supply.minStock;
  return <Tag color={low ? 'red' : 'green'}>{stk}</Tag>;
}
