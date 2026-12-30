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
  Popconfirm,
  Progress,
  Row,
  Select,
  Space,
  Statistic,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useEffect, useState } from 'react';
import { api, getToken } from '../api/client';

const { Title, Paragraph, Text } = Typography;

interface QualityRule {
  id?: number;
  name: string;
  dimension: string;
  targetTable: string;
  targetColumn: string;
  expression: string;
  enabled: boolean;
  severity: string;
}

interface QualityReport {
  id: number;
  ruleCount: number;
  totalRows: number;
  issueRows: number;
  score: number;
  dimensionStats?: string;
  issuesDetail?: string;
  createdAt: string;
}

const DIMENSION_LABEL: Record<string, { color: string; text: string }> = {
  COMPLETENESS: { color: 'blue', text: '完整性' },
  UNIQUENESS: { color: 'green', text: '唯一性' },
  CONSISTENCY: { color: 'orange', text: '一致性' },
  VALIDITY: { color: 'purple', text: '有效性' },
};

export default function DataGovernance() {
  const [rules, setRules] = useState<QualityRule[]>([]);
  const [reports, setReports] = useState<QualityReport[]>([]);
  const [scanning, setScanning] = useState(false);
  const [currentReport, setCurrentReport] = useState<QualityReport | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [form] = Form.useForm();

  const loadData = async () => {
    try {
      const [r, rep] = await Promise.all([
        api.get<QualityRule[]>('/data-governance/rules'),
        api.get<QualityReport[]>('/data-governance/reports'),
      ]);
      setRules(r);
      setReports(rep);
    } catch (e) {
      message.error('加载数据失败');
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleScan = async () => {
    setScanning(true);
    try {
      const report = await api.post<QualityReport>('/data-governance/scan', {});
      setCurrentReport(report);
      message.success(`扫描完成，质量评分 ${report.score} 分`);
      loadData();
    } catch (e) {
      message.error('扫描失败');
    } finally {
      setScanning(false);
    }
  };

  const handleSaveRule = async () => {
    try {
      const values = await form.validateFields();
      await api.post('/data-governance/rules', values);
      message.success('规则已保存');
      setModalOpen(false);
      form.resetFields();
      loadData();
    } catch (e) {
      // 表单校验失败不提示
    }
  };

  const handleDeleteRule = async (id: number) => {
    try {
      const r = await fetch(`/api/data-governance/rules/${id}`, {
        method: 'DELETE',
        headers: { 'X-Auth-Token': getToken() || '' },
      });
      if (!r.ok) throw new Error('删除失败');
      message.success('已删除');
      loadData();
    } catch (e: any) {
      message.error(e.message || '删除失败');
    }
  };

  const latestReport = reports[0];

  return (
    <div style={{ padding: 24 }}>
      <Title level={3}>数据治理中心</Title>
      <Paragraph type="secondary">
        可配置数据质量规则，覆盖完整性、唯一性、一致性、有效性四个维度，自动扫描并生成质量报告与脱敏样本。
      </Paragraph>

      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}>
          <Card>
            <Statistic title="质量评分" value={latestReport?.score ?? '-'} suffix="分" />
            {latestReport && (
              <Progress percent={latestReport.score} showInfo={false} size="small" />
            )}
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="启用规则数" value={rules.filter((r) => r.enabled).length} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="检测总行数" value={latestReport?.totalRows ?? 0} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic
              title="问题行数"
              value={latestReport?.issueRows ?? 0}
              valueStyle={{ color: (latestReport?.issueRows ?? 0) > 0 ? '#cf1322' : '#3f8600' }}
            />
          </Card>
        </Col>
      </Row>

      <Card
        style={{ marginBottom: 16 }}
        title="质量规则"
        extra={
          <Space>
            <Button type="primary" loading={scanning} onClick={handleScan}>
              立即扫描
            </Button>
            <Button
              onClick={() => {
                form.resetFields();
                setModalOpen(true);
              }}
            >
              新增规则
            </Button>
          </Space>
        }
      >
        <Table
          size="small"
          dataSource={rules}
          rowKey="id"
          pagination={false}
          columns={[
            { title: '规则名称', dataIndex: 'name' },
            {
              title: '维度',
              dataIndex: 'dimension',
              render: (d: string) => {
                const meta = DIMENSION_LABEL[d] || { color: 'default', text: d };
                return <Tag color={meta.color}>{meta.text}</Tag>;
              },
            },
            {
              title: '目标',
              render: (_: any, r: QualityRule) => `${r.targetTable}.${r.targetColumn}`,
            },
            { title: '表达式', dataIndex: 'expression' },
            {
              title: '状态',
              dataIndex: 'enabled',
              render: (e: boolean) => (e ? <Tag color="green">启用</Tag> : <Tag>停用</Tag>),
            },
            {
              title: '操作',
              render: (_: any, r: QualityRule) => (
                <Popconfirm title="确认删除该规则？" onConfirm={() => handleDeleteRule(r.id!)}>
                  <Button type="link" danger size="small">
                    删除
                  </Button>
                </Popconfirm>
              ),
            },
          ]}
        />
      </Card>

      {currentReport && (
        <Card title="本次扫描结果" style={{ marginBottom: 16 }}>
          <Descriptions size="small" bordered>
            <Descriptions.Item label="规则数">{currentReport.ruleCount}</Descriptions.Item>
            <Descriptions.Item label="检测行数">{currentReport.totalRows}</Descriptions.Item>
            <Descriptions.Item label="问题行数">{currentReport.issueRows}</Descriptions.Item>
            <Descriptions.Item label="质量评分">{currentReport.score} 分</Descriptions.Item>
          </Descriptions>
          <Alert
            style={{ marginTop: 12 }}
            type={currentReport.score >= 90 ? 'success' : currentReport.score >= 70 ? 'warning' : 'error'}
            showIcon
            message={
              currentReport.score >= 90
                ? '数据质量良好'
                : currentReport.score >= 70
                ? '数据质量一般，建议处理问题项'
                : '数据质量较差，需立即整改'
            }
          />
        </Card>
      )}

      <Card title="历史报告（最近 20 条）">
        <Table
          size="small"
          dataSource={reports}
          rowKey="id"
          pagination={false}
          columns={[
            { title: '时间', dataIndex: 'createdAt' },
            { title: '规则数', dataIndex: 'ruleCount' },
            { title: '检测行数', dataIndex: 'totalRows' },
            { title: '问题行数', dataIndex: 'issueRows' },
            {
              title: '评分',
              dataIndex: 'score',
              render: (s: number) => (
                <Tag color={s >= 90 ? 'green' : s >= 70 ? 'orange' : 'red'}>{s} 分</Tag>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        title="新增质量规则"
        open={modalOpen}
        onCancel={() => setModalOpen(false)}
        onOk={handleSaveRule}
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="规则名称" rules={[{ required: true }]}>
            <Input placeholder="如：患者电话不能为空" />
          </Form.Item>
          <Form.Item name="dimension" label="检测维度" rules={[{ required: true }]}>
            <Select
              options={Object.entries(DIMENSION_LABEL).map(([k, v]) => ({
                value: k,
                label: v.text,
              }))}
            />
          </Form.Item>
          <Form.Item name="targetTable" label="目标表名" rules={[{ required: true }]}>
            <Input placeholder="如：patient" />
          </Form.Item>
          <Form.Item name="targetColumn" label="目标字段名" rules={[{ required: true }]}>
            <Input placeholder="如：phone" />
          </Form.Item>
          <Form.Item name="expression" label="规则表达式" rules={[{ required: true }]}>
            <Input placeholder="NOT_NULL / UNIQUE / RANGE:0-150 / REGEX:..." />
          </Form.Item>
          <Form.Item name="severity" label="严重级别" initialValue="MEDIUM">
            <Select
              options={[
                { value: 'HIGH', label: '高' },
                { value: 'MEDIUM', label: '中' },
                { value: 'LOW', label: '低' },
              ]}
            />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
