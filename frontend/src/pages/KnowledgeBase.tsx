import {
  Alert,
  Button,
  Card,
  Col,
  Divider,
  Empty,
  Input,
  List,
  message,
  Row,
  Select,
  Space,
  Spin,
  Statistic,
  Tag,
  Typography,
  Upload,
} from 'antd';
import { useEffect, useState } from 'react';
import {
  knowledgeApi,
  uploadKnowledgeDocument,
} from '../api/knowledge';
import type { KnowledgeDocument, RagAnswer, RagStatus, SearchResult } from '../api/knowledge';

const { Title, Text, Paragraph } = Typography;
const { Dragger } = Upload;

type SearchMode = 'hybrid' | 'bm25' | 'semantic';

export default function KnowledgeBase() {
  const [status, setStatus] = useState<RagStatus | null>(null);
  const [docs, setDocs] = useState<KnowledgeDocument[]>([]);
  const [loading, setLoading] = useState(true);

  const [query, setQuery] = useState('');
  const [mode, setMode] = useState<SearchMode>('hybrid');
  const [searching, setSearching] = useState(false);
  const [results, setResults] = useState<SearchResult[]>([]);
  const [answer, setAnswer] = useState<RagAnswer | null>(null);

  const [uploading, setUploading] = useState(false);

  const loadAll = async () => {
    setLoading(true);
    try {
      const [st, docResp] = await Promise.all([
        knowledgeApi.status(),
        knowledgeApi.documents(),
      ]);
      setStatus(st);
      setDocs(docResp.documents || []);
    } catch (e) {
      message.error('知识库服务连接失败，请确认 RAG 服务已启动（端口 8002）');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const handleAsk = async () => {
    if (!query.trim()) {
      message.warning('请输入问题');
      return;
    }
    setSearching(true);
    setResults([]);
    setAnswer(null);
    try {
      const resp = await knowledgeApi.ask(query, mode, 4);
      setAnswer(resp);
      setResults(
        resp.sources.map((s) => ({
          text: s.text,
          title: s.title,
          page: s.page,
          heading: s.heading,
          score: s.score,
        })),
      );
    } catch (e) {
      message.error('问答失败: ' + (e as Error).message);
    } finally {
      setSearching(false);
    }
  };

  const handleUpload = async (file: File) => {
    setUploading(true);
    try {
      const resp = await uploadKnowledgeDocument(file, file.name, '前端上传');
      message.success(`《${resp.filename}》索引完成，分块 ${resp.chunks} 个`);
      loadAll();
    } catch (e) {
      message.error('上传失败: ' + (e as Error).message);
    } finally {
      setUploading(false);
    }
    return false; // 阻止 antd 默认上传
  };

  const handleDelete = async (doc: KnowledgeDocument) => {
    try {
      await knowledgeApi.remove(doc.id);
      message.success('已删除');
      loadAll();
    } catch (e) {
      message.error('删除失败');
    }
  };

  return (
    <div style={{ padding: 24 }}>
      <Title level={3}>知识库（RAG）</Title>
      <Paragraph type="secondary">
        基于 bge-small-zh 语义向量 + BM25 关键词 + RRF 融合的混合检索问答系统
      </Paragraph>

      <Spin spinning={loading}>
        {/* 统计卡片 */}
        <Row gutter={16} style={{ marginBottom: 16 }}>
          <Col span={8}>
            <Card>
              <Statistic title="索引文档数" value={docs.length} />
            </Card>
          </Col>
          <Col span={8}>
            <Card>
              <Statistic title="向量块总数" value={status?.chunk_count ?? 0} />
            </Card>
          </Col>
          <Col span={8}>
            <Card>
              <Statistic
                title="检索模式"
                value={status?.mode ? '混合检索' : '未连接'}
              />
            </Card>
          </Col>
        </Row>

        <Row gutter={16}>
          {/* 左侧：问答区 */}
          <Col span={14}>
            <Card title="智能问答">
              <Space.Compact style={{ width: '100%' }}>
                <Select
                  value={mode}
                  onChange={setMode}
                  style={{ width: 110 }}
                  options={[
                    { value: 'hybrid', label: '混合检索' },
                    { value: 'bm25', label: 'BM25' },
                    { value: 'semantic', label: '语义向量' },
                  ]}
                />
                <Input
                  placeholder="输入问题，如：医保住院报销比例是多少"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  onPressEnter={handleAsk}
                />
                <Button type="primary" loading={searching} onClick={handleAsk}>
                  提问
                </Button>
              </Space.Compact>

              {answer && (
                <div style={{ marginTop: 16 }}>
                  <Alert
                    type={answer.has_evidence ? 'success' : 'warning'}
                    showIcon
                    message={
                      answer.llm_used
                        ? '大模型已生成答案'
                        : '本地检索模式（未配置 LLM Key）'
                    }
                    style={{ marginBottom: 12 }}
                  />
                  <Paragraph style={{ whiteSpace: 'pre-wrap' }}>{answer.answer}</Paragraph>
                  <Divider orientation="left" plain>
                    来源引用
                  </Divider>
                  <List
                    size="small"
                    dataSource={answer.sources}
                    renderItem={(s) => (
                      <List.Item>
                        <Space direction="vertical" size={0} style={{ width: '100%' }}>
                          <Space>
                            <Tag color="blue">{s.ref}</Tag>
                            <Text strong>{s.title}</Text>
                            {s.heading && <Tag>{s.heading}</Tag>}
                            <Text type="secondary">score: {s.score}</Text>
                          </Space>
                          <Text type="secondary">{s.text}</Text>
                        </Space>
                      </List.Item>
                    )}
                  />
                </div>
              )}
            </Card>
          </Col>

          {/* 右侧：文档管理 */}
          <Col span={10}>
            <Card title="文档管理">
              <Dragger
                beforeUpload={(file) => {
                  handleUpload(file);
                  return false;
                }}
                showUploadList={false}
                multiple={false}
                disabled={uploading}
              >
                <p className="ant-upload-drag-icon">{uploading ? '⏳' : '📄'}</p>
                <p className="ant-upload-text">点击或拖拽上传文档</p>
                <p className="ant-upload-hint">支持 PDF / Word / Markdown / TXT</p>
              </Dragger>

              <Divider />

              <List
                dataSource={docs}
                locale={{ emptyText: <Empty description="暂无文档" /> }}
                renderItem={(doc) => (
                  <List.Item
                    actions={[
                      <Button type="link" danger size="small" onClick={() => handleDelete(doc)}>
                        删除
                      </Button>,
                    ]}
                  >
                    <List.Item.Meta
                      title={doc.title}
                      description={
                        <Space>
                          <Text type="secondary">{doc.filename}</Text>
                          <Tag color="green">{doc.chunk_count} 块</Tag>
                          <Text type="secondary">{doc.uploaded_at}</Text>
                        </Space>
                      }
                    />
                  </List.Item>
                )}
              />
            </Card>
          </Col>
        </Row>
      </Spin>
    </div>
  );
}
