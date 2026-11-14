import {
  CheckCircleOutlined,
  CloseCircleOutlined,
  DatabaseOutlined,
  InboxOutlined,
  SwapOutlined,
  WarningOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Col,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Row,
  Select,
  Space,
  Statistic,
  Table,
  Tabs,
  Tag,
  message,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import { useCallback, useEffect, useState } from 'react';
import { currentUser } from '../api/auth';
import * as warehouseApi from '../api/warehouse';
import type {
  Drug,
  DrugRequisition,
  DrugRequisitionItem,
  DrugStock,
  RequisitionStatus,
  StockMovement,
  StockMovementType,
} from '../api/types';

const movementTypeMeta: Record<StockMovementType, { text: string; color: string }> = {
  PURCHASE_IN: { text: '采购入库', color: 'blue' },
  REQUISITION_OUT: { text: '请领出库', color: 'orange' },
  STOCK_TAKE_PROFIT: { text: '盘盈', color: 'green' },
  STOCK_TAKE_LOSS: { text: '盘亏', color: 'red' },
  RETURN: { text: '退货', color: 'purple' },
};

const requisitionStatusMeta: Record<RequisitionStatus, { text: string; color: string }> = {
  REQUESTED: { text: '待审核', color: 'default' },
  APPROVED: { text: '已审核', color: 'processing' },
  ISSUED: { text: '已出库', color: 'success' },
  REJECTED: { text: '已驳回', color: 'error' },
};

/** 计算效期标签 */
function expiryTag(s: DrugStock) {
  if (s.expired) {
    return (
      <Tag color="error" icon={<CloseCircleOutlined />}>
        已过期
      </Tag>
    );
  }
  if (s.nearExpiry) {
    return (
      <Tag color="warning" icon={<WarningOutlined />}>
        近效期
      </Tag>
    );
  }
  return (
    <Tag color="success" icon={<CheckCircleOutlined />}>
      正常
    </Tag>
  );
}

export default function DrugWarehouse() {
  const user = currentUser();
  const operatorName = user?.name ?? '药库管理员';

  // 数据
  const [stock, setStock] = useState<DrugStock[]>([]);
  const [movements, setMovements] = useState<StockMovement[]>([]);
  const [requisitions, setRequisitions] = useState<DrugRequisition[]>([]);
  const [drugs, setDrugs] = useState<Drug[]>([]);

  // 加载态
  const [stockLoading, setStockLoading] = useState(false);
  const [movLoading, setMovLoading] = useState(false);
  const [reqLoading, setReqLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  // 弹窗
  const [purchaseOpen, setPurchaseOpen] = useState(false);
  const [requisitionOpen, setRequisitionOpen] = useState(false);
  const [approveOpen, setApproveOpen] = useState(false);
  const [detailOpen, setDetailOpen] = useState(false);
  const [stockTakeOpen, setStockTakeOpen] = useState(false);

  // 选中的请领单 / 库存
  const [activeRequisition, setActiveRequisition] = useState<DrugRequisition | null>(null);
  const [activeStock, setActiveStock] = useState<DrugStock | null>(null);

  // 表单
  const [purchaseForm] = Form.useForm();
  const [requisitionForm] = Form.useForm();
  const [approveForm] = Form.useForm();
  const [stockTakeForm] = Form.useForm();

  const loadStock = useCallback(async () => {
    setStockLoading(true);
    try {
      const data = await warehouseApi.listStock();
      setStock(data ?? []);
    } catch (e) {
      message.error((e as Error).message);
    } finally {
      setStockLoading(false);
    }
  }, []);

  const loadMovements = useCallback(async () => {
    setMovLoading(true);
    try {
      const data = await warehouseApi.listMovements();
      setMovements(data ?? []);
    } catch (e) {
      message.error((e as Error).message);
    } finally {
      setMovLoading(false);
    }
  }, []);

  const loadRequisitions = useCallback(async () => {
    setReqLoading(true);
    try {
      const data = await warehouseApi.listRequisitions();
      setRequisitions(data ?? []);
    } catch (e) {
      message.error((e as Error).message);
    } finally {
      setReqLoading(false);
    }
  }, []);

  const loadDrugs = useCallback(async () => {
    try {
      const data = await warehouseApi.listWarehouseDrugs();
      setDrugs(data ?? []);
    } catch (e) {
      message.error((e as Error).message);
    }
  }, []);

  useEffect(() => {
    loadStock();
    loadMovements();
    loadRequisitions();
    loadDrugs();
  }, [loadStock, loadMovements, loadRequisitions, loadDrugs]);

  // 统计卡片
  const nearExpiryCount = stock.filter((s) => s.nearExpiry && !s.expired).length;
  const expiredCount = stock.filter((s) => s.expired).length;
  const totalStockQty = stock.reduce((sum, s) => sum + (s.quantity ?? 0), 0);
  const pendingRequisitions = requisitions.filter((r) => r.status === 'REQUESTED').length;

  // ---------- 采购入库 ----------
  const openPurchase = () => {
    purchaseForm.resetFields();
    purchaseForm.setFieldsValue({ quantity: 100, productionDate: dayjs(), expiryDate: dayjs().add(24, 'month') });
    setPurchaseOpen(true);
  };

  const submitPurchase = async () => {
    try {
      const v = await purchaseForm.validateFields();
      setSubmitting(true);
      await warehouseApi.purchaseIn({
        drugId: v.drugId,
        batchNo: v.batchNo,
        productionDate: v.productionDate ? dayjs(v.productionDate).format('YYYY-MM-DD') : undefined,
        expiryDate: dayjs(v.expiryDate).format('YYYY-MM-DD'),
        quantity: v.quantity,
        purchasePrice: v.purchasePrice,
        retailPrice: v.retailPrice,
        supplier: v.supplier,
        location: v.location,
        note: v.note,
      });
      message.success('采购入库成功');
      setPurchaseOpen(false);
      loadStock();
      loadMovements();
    } catch (e) {
      if ((e as Error).message) message.error((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  // ---------- 新建请领 ----------
  const openRequisition = () => {
    requisitionForm.resetFields();
    requisitionForm.setFieldsValue({
      applicantName: operatorName,
      requestDeptName: '药房',
      items: [{ drugId: undefined, quantity: 50 }],
    });
    setRequisitionOpen(true);
  };

  const submitRequisition = async () => {
    try {
      const v = await requisitionForm.validateFields();
      const items = (v.items ?? [])
        .filter((it: { drugId?: number }) => it.drugId)
        .map((it: { drugId: number; quantity: number }) => {
          const drug = drugs.find((d) => d.id === it.drugId);
          return {
            drugId: it.drugId,
            drugCode: drug?.code,
            drugName: drug?.name,
            spec: drug?.spec ?? null,
            unit: drug?.unit ?? null,
            quantity: it.quantity,
          };
        });
      if (items.length === 0) {
        message.warning('请至少选择一种药品');
        return;
      }
      setSubmitting(true);
      await warehouseApi.createRequisition({
        requestDeptId: v.requestDeptId,
        requestDeptName: v.requestDeptName,
        applicantName: v.applicantName,
        items,
        note: v.note,
      });
      message.success('请领申请已提交');
      setRequisitionOpen(false);
      loadRequisitions();
    } catch (e) {
      if ((e as Error).message) message.error((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  // ---------- 审核请领 ----------
  const openApprove = (r: DrugRequisition) => {
    setActiveRequisition(r);
    approveForm.resetFields();
    // 取详情含明细
    warehouseApi
      .getRequisition(r.id)
      .then((detail) => {
        setActiveRequisition(detail);
        approveForm.setFieldsValue({
          auditorName: operatorName,
          approved: true,
          items: (detail.items ?? []).map((it) => ({
            itemId: it.id,
            drugId: it.drugId,
            drugName: it.drugName,
            quantity: it.quantity,
            approvedQuantity: it.quantity,
          })),
        });
        setApproveOpen(true);
      })
      .catch((e) => message.error((e as Error).message));
  };

  const submitApprove = async (pass: boolean) => {
    if (!activeRequisition) return;
    try {
      const v = await approveForm.validateFields();
      const items = (v.items ?? []).map((it: { itemId: number; drugId: number; approvedQuantity: number; quantity: number }) => ({
        itemId: it.itemId,
        drugId: it.drugId,
        approvedQuantity: pass ? it.approvedQuantity : it.quantity,
      }));
      setSubmitting(true);
      await warehouseApi.approveRequisition({
        requisitionId: activeRequisition.id,
        items,
        auditorName: v.auditorName,
        approved: pass,
      });
      message.success(pass ? '审核通过' : '已驳回');
      setApproveOpen(false);
      loadRequisitions();
    } catch (e) {
      if ((e as Error).message) message.error((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  // ---------- 出库 ----------
  const issueRequisition = async (id: number) => {
    try {
      setSubmitting(true);
      await warehouseApi.issueRequisition(id);
      message.success('出库成功（FIFO 扣减批次库存）');
      loadRequisitions();
      loadStock();
      loadMovements();
    } catch (e) {
      message.error((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  // ---------- 盘点 ----------
  const openStockTake = (s: DrugStock) => {
    setActiveStock(s);
    stockTakeForm.resetFields();
    stockTakeForm.setFieldsValue({ stockId: s.id, actualQuantity: s.quantity });
    setStockTakeOpen(true);
  };

  const submitStockTake = async () => {
    try {
      const v = await stockTakeForm.validateFields();
      setSubmitting(true);
      await warehouseApi.stockTake({
        stockId: v.stockId,
        actualQuantity: v.actualQuantity,
        note: v.note,
      });
      message.success('盘点完成');
      setStockTakeOpen(false);
      loadStock();
      loadMovements();
    } catch (e) {
      if ((e as Error).message) message.error((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  // ---------- 详情 ----------
  const openDetail = (r: DrugRequisition) => {
    warehouseApi
      .getRequisition(r.id)
      .then((detail) => {
        setActiveRequisition(detail);
        setDetailOpen(true);
      })
      .catch((e) => message.error((e as Error).message));
  };

  // ---------- 列定义 ----------
  const stockColumns: ColumnsType<DrugStock> = [
    { title: '库存编号', dataIndex: 'stockNo', width: 140, fixed: 'left' },
    { title: '药品编码', dataIndex: 'drugCode', width: 110 },
    { title: '药品名称', dataIndex: 'drugName', width: 160 },
    { title: '规格', dataIndex: 'spec', width: 120, render: (v) => v ?? '-' },
    { title: '批号', dataIndex: 'batchNo', width: 120 },
    { title: '生产日期', dataIndex: 'productionDate', width: 110, render: (v) => (v ? dayjs(v).format('YYYY-MM-DD') : '-') },
    {
      title: '效期',
      dataIndex: 'expiryDate',
      width: 130,
      render: (v: string, r) => (
        <Space size={4}>
          <span>{dayjs(v).format('YYYY-MM-DD')}</span>
          {expiryTag(r)}
        </Space>
      ),
    },
    { title: '数量', dataIndex: 'quantity', width: 80, align: 'right' },
    { title: '单位', dataIndex: 'unit', width: 60, render: (v) => v ?? '-' },
    { title: '进价', dataIndex: 'purchasePrice', width: 90, align: 'right', render: (v) => (v != null ? `¥${v}` : '-') },
    { title: '供应商', dataIndex: 'supplier', width: 140, render: (v) => v ?? '-' },
    { title: '库位', dataIndex: 'location', width: 100, render: (v) => v ?? '-' },
    {
      title: '操作',
      key: 'op',
      width: 90,
      fixed: 'right',
      render: (_v, r) => (
        <Button size="small" onClick={() => openStockTake(r)}>
          盘点
        </Button>
      ),
    },
  ];

  const movementColumns: ColumnsType<StockMovement> = [
    { title: '流水号', dataIndex: 'movementNo', width: 150 },
    { title: '时间', dataIndex: 'movementTime', width: 150, render: (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm') : '-') },
    { title: '药品', dataIndex: 'drugName', width: 160 },
    { title: '批号', dataIndex: 'batchNo', width: 120, render: (v) => v ?? '-' },
    {
      title: '类型',
      dataIndex: 'type',
      width: 100,
      render: (v: StockMovementType) => <Tag color={movementTypeMeta[v]?.color}>{movementTypeMeta[v]?.text ?? v}</Tag>,
    },
    { title: '数量', dataIndex: 'quantity', width: 80, align: 'right' },
    { title: '单价', dataIndex: 'unitPrice', width: 90, align: 'right', render: (v) => (v != null ? `¥${v}` : '-') },
    { title: '金额', dataIndex: 'amount', width: 100, align: 'right', render: (v) => (v != null ? `¥${v}` : '-') },
    { title: '对方', dataIndex: 'counterparty', width: 140, render: (v) => v ?? '-' },
    { title: '操作人', dataIndex: 'operatorName', width: 90, render: (v) => v ?? '-' },
    { title: '备注', dataIndex: 'note', ellipsis: true, render: (v) => v ?? '-' },
  ];

  const requisitionColumns: ColumnsType<DrugRequisition> = [
    { title: '请领单号', dataIndex: 'requisitionNo', width: 150, fixed: 'left' },
    { title: '申请科室', dataIndex: 'requestDeptName', width: 110, render: (v) => v ?? '-' },
    { title: '申请人', dataIndex: 'applicantName', width: 90, render: (v) => v ?? '-' },
    { title: '申请时间', dataIndex: 'applyTime', width: 150, render: (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm') : '-') },
    {
      title: '状态',
      dataIndex: 'status',
      width: 100,
      render: (v: RequisitionStatus) => <Tag color={requisitionStatusMeta[v]?.color}>{requisitionStatusMeta[v]?.text ?? v}</Tag>,
    },
    { title: '审核人', dataIndex: 'auditorName', width: 90, render: (v) => v ?? '-' },
    { title: '出库时间', dataIndex: 'issueTime', width: 150, render: (v) => (v ? dayjs(v).format('YYYY-MM-DD HH:mm') : '-') },
    { title: '备注', dataIndex: 'note', ellipsis: true, render: (v) => v ?? '-' },
    {
      title: '操作',
      key: 'op',
      width: 200,
      fixed: 'right',
      render: (_v, r) => (
        <Space size="small">
          <Button size="small" onClick={() => openDetail(r)}>
            详情
          </Button>
          {r.status === 'REQUESTED' && (
            <Button size="small" type="primary" onClick={() => openApprove(r)}>
              审核
            </Button>
          )}
          {r.status === 'APPROVED' && (
            <Popconfirm
              title="确认按 FIFO 出库？"
              description="将按效期升序扣减批次库存"
              onConfirm={() => issueRequisition(r.id)}
              disabled={submitting}
            >
              <Button size="small" type="primary" danger loading={submitting}>
                出库
              </Button>
            </Popconfirm>
          )}
        </Space>
      ),
    },
  ];

  const itemColumns: ColumnsType<DrugRequisitionItem> = [
    { title: '药品编码', dataIndex: 'drugCode', width: 110 },
    { title: '药品名称', dataIndex: 'drugName', width: 160 },
    { title: '规格', dataIndex: 'spec', width: 120, render: (v) => v ?? '-' },
    { title: '单位', dataIndex: 'unit', width: 60, render: (v) => v ?? '-' },
    { title: '申请数量', dataIndex: 'quantity', width: 90, align: 'right' },
    { title: '审核数量', dataIndex: 'approvedQuantity', width: 90, align: 'right', render: (v) => v ?? '-' },
    { title: '出库批次', dataIndex: 'batchNo', width: 120, render: (v) => v ?? '-' },
  ];

  const tabItems = [
    {
      key: 'stock',
      label: (
        <span>
          <DatabaseOutlined /> 批次库存
        </span>
      ),
      children: (
        <>
          <Row gutter={16} style={{ marginBottom: 16 }}>
            <Col span={6}>
              <Card size="small">
                <Statistic title="批次总数" value={stock.length} prefix={<DatabaseOutlined />} />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic
                  title="近效期预警（180天内）"
                  value={nearExpiryCount}
                  valueStyle={{ color: '#fa8c16' }}
                  prefix={<WarningOutlined />}
                />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic
                  title="已过期"
                  value={expiredCount}
                  valueStyle={{ color: '#cf1322' }}
                  prefix={<CloseCircleOutlined />}
                />
              </Card>
            </Col>
            <Col span={6}>
              <Card size="small">
                <Statistic title="库存总量" value={totalStockQty} suffix="件" />
              </Card>
            </Col>
          </Row>
          {(nearExpiryCount > 0 || expiredCount > 0) && (
            <Alert
              type="warning"
              showIcon
              message={`效期预警：${nearExpiryCount} 个批次近效期、${expiredCount} 个批次已过期，请优先出库或退货`}
              style={{ marginBottom: 12 }}
            />
          )}
          <Space style={{ marginBottom: 12 }}>
            <Button type="primary" icon={<InboxOutlined />} onClick={openPurchase}>
              采购入库
            </Button>
            <Button onClick={loadStock}>刷新</Button>
          </Space>
          <Table
            rowKey="id"
            size="small"
            loading={stockLoading}
            columns={stockColumns}
            dataSource={stock}
            scroll={{ x: 1500 }}
            rowClassName={(r) => (r.expired ? 'row-expired' : r.nearExpiry ? 'row-near-expiry' : '')}
            pagination={{ pageSize: 10, showSizeChanger: true }}
          />
        </>
      ),
    },
    {
      key: 'movements',
      label: (
        <span>
          <SwapOutlined /> 库存流水
        </span>
      ),
      children: (
        <>
          <Button style={{ marginBottom: 12 }} onClick={loadMovements}>
            刷新
          </Button>
          <Table
            rowKey="id"
            size="small"
            loading={movLoading}
            columns={movementColumns}
            dataSource={movements}
            scroll={{ x: 1400 }}
            pagination={{ pageSize: 10, showSizeChanger: true }}
          />
        </>
      ),
    },
    {
      key: 'requisition',
      label: (
        <span>
          <InboxOutlined /> 药房请领
          {pendingRequisitions > 0 && (
            <Tag color="red" style={{ marginLeft: 6 }}>
              {pendingRequisitions}
            </Tag>
          )}
        </span>
      ),
      children: (
        <>
          <Space style={{ marginBottom: 12 }}>
            <Button type="primary" icon={<InboxOutlined />} onClick={openRequisition}>
              新建请领
            </Button>
            <Button onClick={loadRequisitions}>刷新</Button>
          </Space>
          <Table
            rowKey="id"
            size="small"
            loading={reqLoading}
            columns={requisitionColumns}
            dataSource={requisitions}
            scroll={{ x: 1300 }}
            pagination={{ pageSize: 10, showSizeChanger: true }}
          />
        </>
      ),
    },
  ];

  return (
    <div>
      <style>{`
        .row-near-expiry { background: #fff7e6 !important; }
        .row-expired { background: #fff1f0 !important; }
      `}</style>
      <Tabs defaultActiveKey="stock" items={tabItems} />

      {/* 采购入库弹窗 */}
      <Modal
        title="采购入库（按批次）"
        open={purchaseOpen}
        onOk={submitPurchase}
        onCancel={() => setPurchaseOpen(false)}
        confirmLoading={submitting}
        width={640}
        okText="入库"
      >
        <Form form={purchaseForm} layout="vertical" initialValues={{ quantity: 100 }}>
          <Row gutter={16}>
            <Col span={24}>
              <Form.Item name="drugId" label="药品" rules={[{ required: true, message: '请选择药品' }]}>
                <Select
                  showSearch
                  placeholder="选择药品"
                  optionFilterProp="label"
                  options={drugs.map((d) => ({
                    value: d.id,
                    label: `${d.name} ${d.spec ?? ''}（编码 ${d.code}）`,
                  }))}
                />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="batchNo" label="批号" rules={[{ required: true, message: '请输入批号' }]}>
                <Input placeholder="如 BH202608001" />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="quantity" label="入库数量" rules={[{ required: true, message: '请输入数量' }]}>
                <InputNumber min={0} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="productionDate" label="生产日期">
                <DatePicker style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="expiryDate" label="效期" rules={[{ required: true, message: '请选择效期' }]}>
                <DatePicker style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="purchasePrice" label="进价（元）">
                <InputNumber min={0} precision={4} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="retailPrice" label="零售价（元）">
                <InputNumber min={0} precision={2} style={{ width: '100%' }} />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="supplier" label="供应商">
                <Input placeholder="如 国药控股" />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="location" label="库位">
                <Input placeholder="如 A区-01-03" />
              </Form.Item>
            </Col>
            <Col span={24}>
              <Form.Item name="note" label="备注">
                <Input.TextArea rows={2} placeholder="入库备注" />
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Modal>

      {/* 新建请领弹窗 */}
      <Modal
        title="药房请领申请"
        open={requisitionOpen}
        onOk={submitRequisition}
        onCancel={() => setRequisitionOpen(false)}
        confirmLoading={submitting}
        width={780}
        okText="提交申请"
      >
        <Form form={requisitionForm} layout="vertical">
          <Row gutter={16}>
            <Col span={8}>
              <Form.Item name="applicantName" label="申请人">
                <Input />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item name="requestDeptName" label="申请科室">
                <Input placeholder="如 门诊药房" />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item name="requestDeptId" label="科室ID">
                <InputNumber style={{ width: '100%' }} placeholder="可选" />
              </Form.Item>
            </Col>
          </Row>
          <Form.Item label="请领明细">
            <Form.List name="items">
              {(fields, { add, remove }) => (
                <>
                  {fields.map((f) => (
                    <Row key={f.key} gutter={8} style={{ marginBottom: 8 }} align="middle">
                      <Col span={14}>
                        <Form.Item
                          name={[f.name, 'drugId']}
                          rules={[{ required: true, message: '请选择药品' }]}
                          style={{ marginBottom: 0 }}
                        >
                          <Select
                            showSearch
                            placeholder="选择药品"
                            optionFilterProp="label"
                            options={drugs.map((d) => ({
                              value: d.id,
                              label: `${d.name} ${d.spec ?? ''}（编码 ${d.code}）`,
                            }))}
                          />
                        </Form.Item>
                      </Col>
                      <Col span={8}>
                        <Form.Item
                          name={[f.name, 'quantity']}
                          rules={[{ required: true, message: '数量' }]}
                          style={{ marginBottom: 0 }}
                        >
                          <InputNumber min={1} placeholder="数量" style={{ width: '100%' }} />
                        </Form.Item>
                      </Col>
                      <Col span={2}>
                        <Button danger size="small" onClick={() => remove(f.name)}>
                          删除
                        </Button>
                      </Col>
                    </Row>
                  ))}
                  <Button type="dashed" onClick={() => add({ quantity: 50 })} style={{ width: '100%' }}>
                    + 添加药品
                  </Button>
                </>
              )}
            </Form.List>
          </Form.Item>
          <Form.Item name="note" label="备注">
            <Input.TextArea rows={2} placeholder="申请备注" />
          </Form.Item>
        </Form>
      </Modal>

      {/* 审核弹窗 */}
      <Modal
        title={`审核请领单 ${activeRequisition?.requisitionNo ?? ''}`}
        open={approveOpen}
        onCancel={() => setApproveOpen(false)}
        footer={[
          <Button key="cancel" onClick={() => setApproveOpen(false)}>
            取消
          </Button>,
          <Button key="reject" danger loading={submitting} onClick={() => submitApprove(false)}>
            驳回
          </Button>,
          <Button key="pass" type="primary" loading={submitting} onClick={() => submitApprove(true)}>
            审核通过
          </Button>,
        ]}
        width={780}
      >
        <Form form={approveForm} layout="vertical">
          <Form.Item name="auditorName" label="审核人">
            <Input />
          </Form.Item>
          <Form.Item label="明细审核（审核数量）">
            <Form.List name="items">
              {(fields) => (
                <Table
                  rowKey={(r) => String(r.key)}
                  size="small"
                  pagination={false}
                  dataSource={fields.map((f, idx) => ({ ...f, idx }))}
                  columns={[
                    {
                      title: '药品',
                      key: 'drugName',
                      render: (_v, _r) => {
                        const it = approveForm.getFieldValue(['items', _r.idx]) as
                          | { drugName?: string; drugCode?: string }
                          | undefined;
                        return it?.drugName ?? it?.drugCode ?? '-';
                      },
                    },
                    {
                      title: '申请数量',
                      key: 'quantity',
                      render: (_v, _r) => {
                        const it = approveForm.getFieldValue(['items', _r.idx]) as { quantity?: number } | undefined;
                        return it?.quantity ?? '-';
                      },
                    },
                    {
                      title: '审核数量',
                      key: 'approvedQuantity',
                      render: (_v, _r) => (
                        <Form.Item name={[_r.idx, 'approvedQuantity']} noStyle>
                          <InputNumber min={0} style={{ width: 120 }} />
                        </Form.Item>
                      ),
                    },
                  ]}
                />
              )}
            </Form.List>
          </Form.Item>
        </Form>
      </Modal>

      {/* 详情弹窗 */}
      <Modal
        title={`请领单详情 ${activeRequisition?.requisitionNo ?? ''}`}
        open={detailOpen}
        onCancel={() => setDetailOpen(false)}
        footer={[<Button key="close" onClick={() => setDetailOpen(false)}>关闭</Button>]}
        width={900}
      >
        {activeRequisition && (
          <>
            <Row gutter={16} style={{ marginBottom: 12 }}>
              <Col span={6}>
                <Statistic title="申请科室" value={activeRequisition.requestDeptName ?? '-'} />
              </Col>
              <Col span={6}>
                <Statistic title="申请人" value={activeRequisition.applicantName ?? '-'} />
              </Col>
              <Col span={6}>
                <div style={{ fontSize: 14, color: '#00000073', marginBottom: 4 }}>状态</div>
                {(() => {
                  const m = requisitionStatusMeta[activeRequisition.status];
                  return (
                    <Tag color={m?.color} style={{ fontSize: 14, padding: '2px 8px' }}>
                      {m?.text ?? activeRequisition.status}
                    </Tag>
                  );
                })()}
              </Col>
              <Col span={6}>
                <Statistic title="申请时间" value={activeRequisition.applyTime ? dayjs(activeRequisition.applyTime).format('YYYY-MM-DD HH:mm') : '-'} />
              </Col>
            </Row>
            <Table
              rowKey="id"
              size="small"
              pagination={false}
              columns={itemColumns}
              dataSource={activeRequisition.items ?? []}
            />
          </>
        )}
      </Modal>

      {/* 盘点弹窗 */}
      <Modal
        title={`库存盘点 ${activeStock?.stockNo ?? ''}`}
        open={stockTakeOpen}
        onOk={submitStockTake}
        onCancel={() => setStockTakeOpen(false)}
        confirmLoading={submitting}
        okText="确认盘点"
      >
        {activeStock && (
          <Form form={stockTakeForm} layout="vertical">
            <p>
              药品：<strong>{activeStock.drugName}</strong>（{activeStock.drugCode}） · 批号
              {activeStock.batchNo} · 效期 {dayjs(activeStock.expiryDate).format('YYYY-MM-DD')}
            </p>
            <p>账面库存：<strong>{activeStock.quantity}</strong> {activeStock.unit ?? '件'}</p>
            <Form.Item name="stockId" hidden>
              <InputNumber />
            </Form.Item>
            <Form.Item name="actualQuantity" label="实盘数量" rules={[{ required: true, message: '请输入实盘数量' }]}>
              <InputNumber min={0} style={{ width: '100%' }} />
            </Form.Item>
            <Form.Item name="note" label="备注">
              <Input.TextArea rows={2} placeholder="盘点备注（可选）" />
            </Form.Item>
            <Alert
              type="info"
              showIcon
              message="实盘 > 账面 记为盘盈；实盘 < 账面 记为盘亏。系统自动生成流水并调整库存。"
            />
          </Form>
        )}
      </Modal>
    </div>
  );
}
