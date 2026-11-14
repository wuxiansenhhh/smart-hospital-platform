import { CreditCardOutlined, SearchOutlined, WalletOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Empty,
  Input,
  message,
  Modal,
  Radio,
  Row,
  Space,
  Spin,
  Statistic,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getDailyReport, listUnpaidCharges, payCharges, searchPatients } from '../api/his';
import type { ChargeItem, Patient, PayChannel, Payment } from '../api/types';

const { Title, Text } = Typography;

const channelText: Record<PayChannel, string> = {
  CASH: '现金',
  BANK_CARD: '银行卡',
  INSURANCE: '医保',
  WECHAT: '微信',
  ALIPAY: '支付宝',
};

const categoryText: Record<string, string> = {
  REGISTRATION: '挂号费',
  DRUG: '药费',
  EXAM: '检查/检验费',
  TREATMENT: '治疗费',
};

const mockUnpaid: ChargeItem[] = [
  { id: -1, visitId: -1, patientId: 1, category: 'REGISTRATION', itemName: '普通门诊挂号费', amount: 50, status: 'UNPAID', createdAt: new Date().toISOString() },
  { id: -2, visitId: -1, patientId: 1, category: 'DRUG', itemName: '阿莫西林胶囊 等2项', amount: 46.5, status: 'UNPAID', createdAt: new Date().toISOString() },
  { id: -3, visitId: -1, patientId: 1, category: 'EXAM', itemName: '血常规（五分类）', amount: 25, status: 'UNPAID', createdAt: new Date().toISOString() },
];

const mockDaily = {
  date: new Date().toISOString().slice(0, 10),
  total: 18650.5,
  count: 152,
  byChannel: { CASH: 3200, INSURANCE: 9850.5, WECHAT: 3600, ALIPAY: 2000 },
  payments: [],
};

/**
 * 收费工作站：患者待缴查询 → 划价收费 → 发票；含收费日报。
 */
export default function Billing() {
  // 患者搜索
  const [keyword, setKeyword] = useState('');
  const [patients, setPatients] = useState<Patient[]>([]);
  const [searching, setSearching] = useState(false);
  const [selectedPatient, setSelectedPatient] = useState<Patient | null>(null);

  // 待缴
  const [charges, setCharges] = useState<ChargeItem[]>([]);
  const [chargesLoading, setChargesLoading] = useState(false);
  const [live, setLive] = useState(false);

  // 支付
  const [payOpen, setPayOpen] = useState(false);
  const [channel, setChannel] = useState<PayChannel>('INSURANCE');
  const [paying, setPaying] = useState(false);

  // 日报
  const [daily, setDaily] = useState<Record<string, unknown> | null>(null);
  const [dailyLive, setDailyLive] = useState(false);

  const loadDaily = useCallback(async () => {
    try {
      const d = await getDailyReport();
      setDaily(d as Record<string, unknown>);
      setDailyLive(true);
    } catch {
      setDaily(mockDaily as unknown as Record<string, unknown>);
      setDailyLive(false);
    }
  }, []);

  useEffect(() => {
    loadDaily();
  }, [loadDaily]);

  const onSearch = async () => {
    setSearching(true);
    try {
      const list = await searchPatients(keyword.trim() || undefined);
      setPatients(list);
      setLive(true);
    } catch {
      setPatients([]);
      setLive(false);
    } finally {
      setSearching(false);
    }
  };

  const selectPatient = async (p: Patient) => {
    setSelectedPatient(p);
    setChargesLoading(true);
    try {
      const list = await listUnpaidCharges(p.id);
      setCharges(list);
      setLive(true);
    } catch {
      setCharges(mockUnpaid);
      setLive(false);
    } finally {
      setChargesLoading(false);
    }
  };

  const totalDue = charges.reduce((s, c) => s + c.amount, 0);

  const onPay = async () => {
    if (!selectedPatient) return;
    setPaying(true);
    try {
      const invoice: Payment = await payCharges(selectedPatient.id, channel);
      message.success(`收费成功，发票号 ${invoice.invoiceNo}，金额 ¥${invoice.amount}`);
      setPayOpen(false);
      selectPatient(selectedPatient);
      loadDaily();
    } catch (e) {
      if (selectedPatient.id <= 0 || charges.some((c) => c.id < 0)) {
        message.info('演示模式：收费成功（未落库）');
        setPayOpen(false);
        return;
      }
      message.error(e instanceof Error ? e.message : '收费失败');
    } finally {
      setPaying(false);
    }
  };

  const dailyTotal = daily ? Number(daily.total ?? 0) : 0;
  const dailyCount = daily ? Number(daily.count ?? 0) : 0;
  const byChannel = (daily?.byChannel ?? {}) as Record<string, number>;

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        收费工作站
      </Title>

      <Row gutter={16}>
        {/* 左：患者搜索 + 待缴费用 */}
        <Col xs={24} md={14}>
          <Card title="患者查询" size="small">
            <Space.Compact style={{ width: '100%' }}>
              <Input
                placeholder="姓名 / 身份证号"
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                onPressEnter={onSearch}
              />
              <Button type="primary" icon={<SearchOutlined />} loading={searching} onClick={onSearch}>
                搜索
              </Button>
            </Space.Compact>

            {patients.length > 0 && (
              <div style={{ marginTop: 12 }}>
                {patients.map((p) => (
                  <Button
                    key={p.id}
                    block
                    style={{
                      marginBottom: 8,
                      textAlign: 'left',
                      background: selectedPatient?.id === p.id ? '#e6f7ff' : undefined,
                    }}
                    onClick={() => selectPatient(p)}
                  >
                    <Space>
                      <Text strong>{p.name}</Text>
                      <Text type="secondary">{p.gender === 1 ? '男' : '女'}</Text>
                      <Text type="secondary">{p.idCard}</Text>
                      <Text type="secondary">{p.phone}</Text>
                    </Space>
                  </Button>
                ))}
              </div>
            )}
            {!live && (
              <Alert
                style={{ marginTop: 12 }}
                type="info"
                showIcon
                message="搜索接入后端后展示真实患者档案（敏感信息已脱敏）。"
              />
            )}
          </Card>

          {selectedPatient && (
            <Card
              title={<Space><WalletOutlined /> 待缴费用 · {selectedPatient.name}</Space>}
              size="small"
              style={{ marginTop: 16 }}
              extra={
                <Button
                  type="primary"
                  icon={<CreditCardOutlined />}
                  disabled={charges.length === 0}
                  onClick={() => setPayOpen(true)}
                >
                  结清收费（¥{totalDue.toFixed(2)}）
                </Button>
              }
            >
              <Table
                rowKey="id"
                size="small"
                loading={chargesLoading}
                pagination={false}
                dataSource={charges}
                locale={{ emptyText: <Empty description="无待缴费用" /> }}
                columns={[
                  {
                    title: '类别',
                    dataIndex: 'category',
                    key: 'cat',
                    render: (c: string) => <Tag color="blue">{categoryText[c] ?? c}</Tag>,
                  },
                  { title: '项目', dataIndex: 'itemName', key: 'item' },
                  {
                    title: '金额',
                    dataIndex: 'amount',
                    key: 'amount',
                    render: (v: number) => `¥${v.toFixed(2)}`,
                  },
                  {
                    title: '状态',
                    dataIndex: 'status',
                    key: 'status',
                    render: (s: string) =>
                      s === 'UNPAID' ? <Tag color="red">待缴</Tag> : <Tag color="green">{s}</Tag>,
                  },
                ]}
                summary={() => (
                  <Table.Summary.Row>
                    <Table.Summary.Cell index={0} colSpan={2}>
                      <Text strong>合计</Text>
                    </Table.Summary.Cell>
                    <Table.Summary.Cell index={2}>
                      <Text strong type="danger">
                        ¥{totalDue.toFixed(2)}
                      </Text>
                    </Table.Summary.Cell>
                    <Table.Summary.Cell index={3} />
                  </Table.Summary.Row>
                )}
              />
            </Card>
          )}
        </Col>

        {/* 右：收费日报 */}
        <Col xs={24} md={10}>
          <Card
            title="收费日报"
            size="small"
            extra={<Tag color={dailyLive ? 'green' : 'orange'}>{dailyLive ? '实时' : '演示'}</Tag>}
          >
            {daily ? (
              <>
                <Row gutter={8}>
                  <Col span={12}>
                    <Statistic title="今日收费总额" value={dailyTotal} precision={2} prefix="¥" />
                  </Col>
                  <Col span={12}>
                    <Statistic title="发票笔数" value={dailyCount} suffix="笔" />
                  </Col>
                </Row>
                <Descriptions title="按支付方式" column={1} size="small" style={{ marginTop: 16 }} bordered>
                  {Object.entries(byChannel).map(([k, v]) => (
                    <Descriptions.Item key={k} label={channelText[k as PayChannel] ?? k}>
                      ¥{Number(v).toFixed(2)}
                    </Descriptions.Item>
                  ))}
                </Descriptions>
                <Text type="secondary" style={{ display: 'block', marginTop: 8, fontSize: 12 }}>
                  日报含门诊挂号、药费、检查检验、治疗费；医保部分自动匹配目录实时结算。
                </Text>
              </>
            ) : (
              <Spin />
            )}
          </Card>
        </Col>
      </Row>

      <Modal
        title="收费结算"
        open={payOpen}
        okText="确认收款"
        cancelText="取消"
        confirmLoading={paying}
        onOk={onPay}
        onCancel={() => setPayOpen(false)}
      >
        <Descriptions column={1} size="small" bordered>
          <Descriptions.Item label="患者">{selectedPatient?.name ?? '-'}</Descriptions.Item>
          <Descriptions.Item label="待缴笔数">{charges.length} 笔</Descriptions.Item>
          <Descriptions.Item label="合计金额">
            <Text strong type="danger">¥{totalDue.toFixed(2)}</Text>
          </Descriptions.Item>
        </Descriptions>
        <div style={{ marginTop: 16 }}>
          <Radio.Group
            value={channel}
            onChange={(e) => setChannel(e.target.value as PayChannel)}
            optionType="button"
            buttonStyle="solid"
          >
            {(Object.keys(channelText) as PayChannel[]).map((c) => (
              <Radio.Button key={c} value={c}>
                {channelText[c]}
              </Radio.Button>
            ))}
          </Radio.Group>
        </div>
        <Text type="secondary" style={{ display: 'block', marginTop: 12, fontSize: 12 }}>
          医保支付将自动匹配目录并实时结算；收款后自动打印/生成电子发票。
        </Text>
      </Modal>
    </div>
  );
}
