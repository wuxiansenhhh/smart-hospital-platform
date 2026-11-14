import { MedicineBoxOutlined, WarningOutlined } from '@ant-design/icons';
import {
  Alert,
  Badge,
  Button,
  Card,
  Col,
  Descriptions,
  Empty,
  List,
  message,
  Modal,
  Row,
  Space,
  Spin,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import {
  cancelPrescription,
  dispensePrescription,
  getPrescription,
  listPendingPrescriptions,
} from '../api/his';
import type { Prescription, PrescriptionItem } from '../api/types';

const { Title, Text, Paragraph } = Typography;

/** 演示回退数据 */
const mockPending: Prescription[] = [
  {
    id: -1,
    prescriptionNo: 'RX-MOCK-0001',
    visitId: -1,
    patientId: 1,
    patientName: '张三',
    doctorId: 1,
    doctorName: '张伟',
    deptName: '内科',
    status: 'CREATED',
    totalAmount: 46.5,
    reviewNotes: '["提示：阿莫西林为青霉素类，用药前请确认皮试结果"]',
    items: [
      {
        drugId: 1,
        drugName: '阿莫西林胶囊',
        drugSpec: '0.25g×24粒',
        quantity: 2,
        usage: '口服',
        dosage: '0.5g',
        frequency: 'tid',
        days: 5,
        unitPrice: 12.5,
        amount: 25,
      },
      {
        drugId: 2,
        drugName: '布洛芬缓释胶囊',
        drugSpec: '0.3g×20粒',
        quantity: 1,
        usage: '口服',
        dosage: '0.3g',
        frequency: 'bid',
        days: 3,
        unitPrice: 21.5,
        amount: 21.5,
      },
    ],
    createdAt: new Date().toISOString(),
  },
];

const statusTag = (s: Prescription['status']) => {
  const map: Record<string, { color: string; text: string }> = {
    CREATED: { color: 'processing', text: '待发药' },
    DISPENSED: { color: 'success', text: '已发药' },
    CANCELLED: { color: 'default', text: '已取消' },
  };
  const v = map[s] ?? { color: 'default', text: s };
  return <Tag color={v.color}>{v.text}</Tag>;
};

/**
 * 药房工作站：接收医生处方 → 药师审核（合理用药提示）→ 配药发药。
 */
export default function Pharmacy() {
  const [list, setList] = useState<Prescription[]>([]);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);
  const [detail, setDetail] = useState<Prescription | null>(null);
  const [detailOpen, setDetailOpen] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await listPendingPrescriptions();
      setList(data);
      setLive(true);
    } catch {
      setList(mockPending);
      setLive(false);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const showDetail = async (rx: Prescription) => {
    setDetailOpen(true);
    setDetail(null);
    try {
      const full = await getPrescription(rx.id);
      setDetail(full);
    } catch {
      setDetail(rx); // 演示模式直接用列表数据
    }
  };

  const onDispense = (rx: Prescription) => {
    if (rx.id < 0) {
      message.info('演示模式：发药成功（未落库）');
      setList((prev) => prev.filter((p) => p.id !== rx.id));
      return;
    }
    Modal.confirm({
      title: '确认发药？',
      content: `处方 ${rx.prescriptionNo} · 患者 ${rx.patientName ?? '-'} · 金额 ¥${rx.totalAmount ?? '-'}`,
      okText: '确认发药',
      onOk: async () => {
        setBusyId(rx.id);
        try {
          await dispensePrescription(rx.id);
          message.success(`发药成功：${rx.prescriptionNo}，已扣减库存并计费`);
          load();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '发药失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const onCancel = (rx: Prescription) => {
    if (rx.id < 0) {
      message.info('演示模式：处方已取消');
      setList((prev) => prev.filter((p) => p.id !== rx.id));
      return;
    }
    Modal.confirm({
      title: '取消该处方？',
      content: `取消后药品将退回库存，费用作废。处方 ${rx.prescriptionNo}`,
      okText: '确认取消',
      okButtonProps: { danger: true },
      onOk: async () => {
        setBusyId(rx.id);
        try {
          await cancelPrescription(rx.id);
          message.success('处方已取消');
          load();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '取消失败');
        } finally {
          setBusyId(null);
        }
      },
    });
  };

  const parseReviewNotes = (raw?: string | null): string[] => {
    if (!raw) return [];
    try {
      const arr = JSON.parse(raw);
      return Array.isArray(arr) ? arr.map(String) : [raw];
    } catch {
      return [raw];
    }
  };

  const columns = [
    { title: '处方号', dataIndex: 'prescriptionNo', key: 'no' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    { title: '科室', dataIndex: 'deptName', key: 'dept', render: (v?: string) => v ?? '-' },
    { title: '医生', dataIndex: 'doctorName', key: 'doctor', render: (v?: string) => v ?? '-' },
    {
      title: '金额',
      dataIndex: 'totalAmount',
      key: 'amount',
      render: (v?: number) => (v != null ? `¥${v.toFixed(2)}` : '-'),
    },
    {
      title: '审核提示',
      dataIndex: 'reviewNotes',
      key: 'review',
      render: (raw?: string | null) => {
        const notes = parseReviewNotes(raw);
        if (notes.length === 0) return <Tag color="green">通过</Tag>;
        return (
          <Space size={4} wrap>
            {notes.map((n, i) => (
              <Tag key={i} color="orange" icon={<WarningOutlined />}>
                {n.length > 18 ? `${n.slice(0, 18)}…` : n}
              </Tag>
            ))}
          </Space>
        );
      },
    },
    { title: '状态', dataIndex: 'status', key: 'status', render: (s: Prescription['status']) => statusTag(s) },
    {
      title: '操作',
      key: 'action',
      render: (_: unknown, rx: Prescription) => (
        <Space>
          <Button size="small" onClick={() => showDetail(rx)}>
            详情
          </Button>
          <Button
            type="primary"
            size="small"
            loading={busyId === rx.id}
            disabled={rx.status !== 'CREATED'}
            onClick={() => onDispense(rx)}
          >
            发药
          </Button>
          <Button danger size="small" disabled={rx.status !== 'CREATED'} onClick={() => onCancel(rx)}>
            取消
          </Button>
        </Space>
      ),
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        药房工作站
      </Title>
      {!live && (
        <Alert
          type="warning"
          showIcon
          message="后端未连接，展示演示数据；启动后端后自动加载真实待发药处方。"
          style={{ marginBottom: 16 }}
        />
      )}

      <Row gutter={16}>
        <Col span={24}>
          <Card
            title={
              <Space>
                <MedicineBoxOutlined />
                待发药处方
                <Badge count={live ? list.length : 0} color="#faad14" />
              </Space>
            }
            size="small"
            extra={loading ? <Spin size="small" /> : <Tag color={live ? 'green' : 'orange'}>{live ? '实时' : '演示'}</Tag>}
          >
            <Table
              rowKey="id"
              size="small"
              loading={loading}
              columns={columns}
              dataSource={list}
              pagination={false}
              locale={{ emptyText: <Empty description="暂无待发药处方" /> }}
              scroll={{ x: 900 }}
            />
          </Card>
        </Col>
      </Row>

      <Modal
        title={`处方详情 · ${detail?.prescriptionNo ?? ''}`}
        open={detailOpen}
        footer={null}
        onCancel={() => setDetailOpen(false)}
        width={720}
      >
        {detail ? (
          <>
            <Descriptions size="small" column={2} bordered>
              <Descriptions.Item label="患者">{detail.patientName ?? '-'}</Descriptions.Item>
              <Descriptions.Item label="科室/医生">
                {detail.deptName ?? '-'} / {detail.doctorName ?? '-'}
              </Descriptions.Item>
              <Descriptions.Item label="状态">{statusTag(detail.status)}</Descriptions.Item>
              <Descriptions.Item label="总金额">
                ¥{(detail.totalAmount ?? 0).toFixed(2)}
              </Descriptions.Item>
            </Descriptions>

            <Title level={5} style={{ marginTop: 16 }}>
              药品明细
            </Title>
            <Table
              rowKey={(r: PrescriptionItem) => `${r.drugId}-${r.drugName}`}
              size="small"
              pagination={false}
              dataSource={detail.items ?? []}
              columns={[
                { title: '药品', dataIndex: 'drugName', key: 'name' },
                { title: '规格', dataIndex: 'drugSpec', key: 'spec', render: (v?: string) => v ?? '-' },
                { title: '数量', dataIndex: 'quantity', key: 'qty' },
                {
                  title: '用法用量',
                  key: 'usage',
                  render: (_: unknown, r: PrescriptionItem) =>
                    `${r.usage ?? '-'} / ${r.dosage ?? '-'} / ${r.frequency ?? '-'} / ${r.days ?? '-'}天`,
                },
                {
                  title: '金额',
                  dataIndex: 'amount',
                  key: 'amount',
                  render: (v: number) => `¥${v.toFixed(2)}`,
                },
              ]}
            />

            {parseReviewNotes(detail.reviewNotes).length > 0 && (
              <>
                <Title level={5} style={{ marginTop: 16 }}>
                  合理用药审核
                </Title>
                {parseReviewNotes(detail.reviewNotes).map((n, i) => (
                  <Alert
                    key={i}
                    type="warning"
                    showIcon
                    icon={<WarningOutlined />}
                    message={n}
                    style={{ marginBottom: 8 }}
                  />
                ))}
              </>
            )}
            <Paragraph type="secondary" style={{ marginTop: 12, fontSize: 12 }}>
              发药前请完成「核对 → 配药 → 发药」三查七对；审核提示不阻断发药，请人工复核。
            </Paragraph>
          </>
        ) : (
          <div style={{ textAlign: 'center', padding: 32 }}>
            <Spin />
          </div>
        )}
      </Modal>
    </div>
  );
}
