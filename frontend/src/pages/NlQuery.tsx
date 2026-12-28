import {
  Alert,
  Button,
  Card,
  Col,
  Input,
  message,
  Row,
  Space,
  Spin,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useEffect, useState } from 'react';
import { api } from '../api/client';

const { Title, Paragraph, Text } = Typography;

interface QueryResult {
  question: string;
  sql: string;
  columns: string[];
  rows: string[][];
  row_count: number;
  elapsed_ms?: number;
  error?: string;
  auto_fixed: boolean;
}

export default function NlQuery() {
  const [question, setQuestion] = useState('');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<QueryResult | null>(null);
  const [schemaTables, setSchemaTables] = useState<Record<string, string>>({});

  useEffect(() => {
    api
      .get<{ allowed_tables: Record<string, string> }>('/analytics/schema')
      .then((r) => setSchemaTables(r.allowed_tables || {}))
      .catch(() => {});
  }, []);

  const handleQuery = async () => {
    if (!question.trim()) {
      message.warning('请输入问题');
      return;
    }
    setLoading(true);
    setResult(null);
    try {
      const r = await api.post<QueryResult>('/analytics/query', {
        question,
        auto_fix: true,
      });
      setResult(r);
      if (r.error) {
        message.warning('查询执行出错，但已返回 SQL');
      }
    } catch (e: any) {
      message.error('查询失败: ' + (e?.message || e));
    } finally {
      setLoading(false);
    }
  };

  // 把 columns + rows 转成 antd Table 需要的格式
  const tableColumns = result?.columns.map((c, i) => ({
    title: c,
    dataIndex: String(i),
    key: String(i),
  }));
  const tableData = result?.rows.map((row, i) => {
    const obj: Record<string, string> = { key: String(i) };
    row.forEach((v, j) => (obj[String(j)] = v || '-'));
    return obj;
  });

  const exampleQuestions = [
    '昨天各个科室的门诊量排名',
    '药品库存不足 50 的药品有哪些',
    '收费金额最高的 10 笔订单',
  ];

  return (
    <div style={{ padding: 24 }}>
      <Title level={3}>智能数据分析（Text-to-SQL）</Title>
      <Paragraph type="secondary">
        用自然语言查询业务数据库，系统自动生成 SQL、安全校验并返回统计表格。所有查询仅只读，禁止写操作。
      </Paragraph>

      <Card style={{ marginBottom: 16 }}>
        <Space.Compact style={{ width: '100%' }}>
          <Input
            placeholder="输入问题，如：昨天各科室门诊量排名"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            onPressEnter={handleQuery}
          />
          <Button type="primary" loading={loading} onClick={handleQuery}>
            查询
          </Button>
        </Space.Compact>
        <Space style={{ marginTop: 8 }} wrap>
          <Text type="secondary">试试：</Text>
          {exampleQuestions.map((q) => (
            <Button key={q} size="small" onClick={() => setQuestion(q)}>
              {q}
            </Button>
          ))}
        </Space>
      </Card>

      {result && (
        <Spin spinning={loading}>
          <Alert
            type={result.error ? 'error' : 'success'}
            showIcon
            style={{ marginBottom: 12 }}
            message={
              result.error
                ? `SQL 执行出错（${result.error}）`
                : `查询成功，返回 ${result.row_count} 行，耗时 ${String(result.elapsed_ms ?? '-')}ms` +
                  (result.auto_fixed ? '（已自动修复 SQL）' : '')
            }
          />

          <Card size="small" title="生成的 SQL" style={{ marginBottom: 16 }}>
            <pre style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{result.sql}</pre>
          </Card>

          {!result.error && result.rows.length > 0 && (
            <Table
              size="small"
              columns={tableColumns}
              dataSource={tableData}
              pagination={{ pageSize: 10, showSizeChanger: true }}
              scroll={{ x: true }}
            />
          )}
          {!result.error && result.rows.length === 0 && (
            <Alert type="info" message="查询成功，但没有匹配的数据" />
          )}
        </Spin>
      )}

      <Card size="small" title="可查询的业务表（白名单）" style={{ marginTop: 16 }}>
        <Row gutter={[8, 8]}>
          {Object.entries(schemaTables).map(([table, desc]) => (
            <Col key={table} span={8}>
              <Tag color="geekblue">{table}</Tag>
              <Text type="secondary" style={{ fontSize: 12 }}>
                {' '}
                {desc}
              </Text>
            </Col>
          ))}
        </Row>
      </Card>
    </div>
  );
}
