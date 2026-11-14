import { ThunderboltOutlined, WarningOutlined, ExperimentOutlined, DashboardOutlined, FileDoneOutlined, EyeOutlined, FileImageOutlined, BulbOutlined, PlusOutlined } from '@ant-design/icons';
import {
  Alert,
  Badge,
  Button,
  Card,
  Descriptions,
  Divider,
  Empty,
  Form,
  Image,
  Input,
  InputNumber,
  List,
  message,
  Modal,
  Segmented,
  Select,
  Slider,
  Space,
  Spin,
  Table,
  Tabs,
  Tag,
  Tooltip,
  Typography,
} from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { aiEcg } from '../api/ai';
import type { AiEcg } from '../api/ai';
import { collectSpecimen, generateResults, listCriticalConfigs, listResultsByRequest, listSpecimens, listUnsentCritical, notifyCritical, receiveSpecimen, rejectSpecimen, releaseRequestResults } from '../api/lab';
import { listPendingExams, submitExamReport } from '../api/his';
import type { ExamRequest, ExamType, LabCriticalConfig, LabResult, LabSpecimen, PacsImage, PacsReportTemplate } from '../api/types';
import { getReportTemplates, listImagesByRequest, listUnreportedPacs, saveStructuredReport, uploadImages } from '../api/pacs';
import QcChart from './QcChart';

const { Title, Text, Paragraph } = Typography;
const { TextArea } = Input;

/** 演示回退数据 */
const mockExams: Record<ExamType, ExamRequest[]> = {
  LIS: [
    { id: -1, examNo: 'LAB-MOCK-0001', visitId: -1, patientId: 1, patientName: '张三',
      doctorId: 1, examType: 'LIS', itemName: '血常规（五分类）', status: 'ORDERED',
      clinicalNote: '咽痛咳嗽3天，排查感染', createdAt: new Date().toISOString() },
  ],
  PACS: [],
  ECG: [],
};

const typeText: Record<ExamType, string> = { LIS: '检验', PACS: '影像', ECG: '心电' };

const modalityText: Record<string, { label: string; color: string }> = {
  CT: { label: 'CT', color: 'blue' },
  MR: { label: 'MRI', color: 'purple' },
  DR: { label: 'DR/X光', color: 'green' },
  US: { label: 'B超', color: 'orange' },
  DSA: { label: 'DSA', color: 'cyan' },
  ECT: { label: 'ECT', color: 'magenta' },
};

// ============ LIS 增强：标本状态中文映射 ============
const specimenStatusLabel: Record<string, { label: string; color: string }> = {
  COLLECTED: { label: '已采集', color: 'processing' },
  RECEIVED:  { label: '已核收', color: 'blue' },
  IN_PROGRESS:{ label: '检测中', color: 'cyan' },
  COMPLETED: { label: '已完成', color: 'green' },
  REJECTED:  { label: '已退回', color: 'red' },
};

const resultStatusLabel: Record<string, { label: string; color: string }> = {
  PENDING:  { label: '待审核', color: 'default' },
  REVIEWED: { label: '已审核', color: 'blue' },
  RELEASED: { label: '已发布', color: 'green' },
};

/**
 * 医技工作站：LIS（检验）增强 → 标本管理/仪器联机/危急值/质控图；PACS/ECG 保留原报告书写流程。
 */
export default function ExamStation() {
  const [activeType, setActiveType] = useState<ExamType>('LIS');
  const [data, setData] = useState<ExamRequest[]>([]);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);

  // PACS/ECG 报告书写 Modal
  const [reportTarget, setReportTarget] = useState<ExamRequest | null>(null);
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [aiLoading, setAiLoading] = useState(false);
  const [aiResult, setAiResult] = useState<AiEcg | null>(null);
  const [aiHr, setAiHr] = useState<number | null>(null);
  const [aiHint, setAiHint] = useState('');

  // === LIS 增强状态 ===
  const [lisSubTab, setLisSubTab] = useState('apply');  // apply/specimen/result/qc
  const [specimens, setSpecimens] = useState<LabSpecimen[]>([]);
  const [specimenFilter, setSpecimenFilter] = useState<string | null>(null);
  const [criticalConfigs, setCriticalConfigs] = useState<LabCriticalConfig[]>([]);
  const [criticalList, setCriticalList] = useState<LabResult[]>([]);  // 未处理危急值

  // 检验结果页
  const [resultRequestId, setResultRequestId] = useState<number | null>(null);
  const [resultLoading, setResultLoading] = useState(false);
  const [results, setResults] = useState<LabResult[]>([]);
  const [generating, setGenerating] = useState(false);
  const [releasing, setReleasing] = useState(false);

  // === PACS 增强状态 ===
  const [pacsSubTab, setPacsSubTab] = useState('list');  // list/view/report
  const [pacsFilter, setPacsFilter] = useState<string>('ALL'); // ALL / IN_PROGRESS / REPORTED
  const [pacsImages, setPacsImages] = useState<PacsImage[]>([]);
  const [selectedPacsId, setSelectedPacsId] = useState<number | null>(null);
  const [currentImageIdx, setCurrentImageIdx] = useState(0);
  const [wc, setWc] = useState(40);   // 窗宽
  const [ww, setWw] = useState(400);  // 窗位
  const [templates, setTemplates] = useState<PacsReportTemplate[]>([]);
  const [templateModalOpen, setTemplateModalOpen] = useState(false);
  const [uploading, setUploading] = useState(false);

  // === 加载 ===
  const load = useCallback(async (type: ExamType) => {
    setLoading(true);
    try {
      const list = await listPendingExams(type);
      setData(list);
      setLive(true);
    } catch {
      setData(mockExams[type] ?? []);
      setLive(false);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadSpecimens = useCallback(async () => {
    try {
      const s = await listSpecimens(specimenFilter ?? undefined);
      setSpecimens(s);
    } catch {}
  }, [specimenFilter]);

  const loadCritical = useCallback(async () => {
    try {
      const [c, cfg] = await Promise.all([listUnsentCritical(), listCriticalConfigs()]);
      setCriticalList(c);
      setCriticalConfigs(cfg);
    } catch {}
  }, []);

  const loadResults = useCallback(async (rid: number) => {
    setResultLoading(true);
    try {
      const r = await listResultsByRequest(rid);
      setResults(r);
    } catch { setResults([]); }
    finally { setResultLoading(false); }
  }, []);

  useEffect(() => { load(activeType); }, [activeType, load]);

  // LIS 子标签切换时加载对应数据
  useEffect(() => {
    if (activeType !== 'LIS') return;
    if (lisSubTab === 'specimen') loadSpecimens();
    if (lisSubTab === 'result' && resultRequestId) loadResults(resultRequestId);
    loadCritical();
  }, [activeType, lisSubTab, specimenFilter, resultRequestId, loadSpecimens, loadCritical, loadResults]);

  // === PACS 加载 ===
  const loadPacsImages = useCallback(async (requestId: number) => {
    try {
      const imgs = await listImagesByRequest(requestId);
      setPacsImages(imgs);
      setCurrentImageIdx(0);
      if (imgs.length > 0) {
        const img = imgs[0];
        setWc(img.windowCenter ?? 40);
        setWw(img.windowWidth ?? 400);
      }
    } catch { setPacsImages([]); }
  }, []);

  // 切换到 PACS tab 时加载模板
  useEffect(() => {
    if (activeType !== 'PACS') return;
    getReportTemplates().then(setTemplates).catch(() => {});
  }, [activeType]);

  // 选中 PACS 申请时加载影像
  useEffect(() => {
    if (selectedPacsId && activeType === 'PACS') {
      loadPacsImages(selectedPacsId);
    }
  }, [selectedPacsId, activeType, loadPacsImages]);

  // === 操作：标本 ===
  const onCollect = async (exam: ExamRequest) => {
    Modal.confirm({
      title: '采集标本',
      content: `对申请单 ${exam.examNo} (${exam.itemName}) 采集标本？`,
      okText: '采集（血液）',
      okButtonProps: { type: 'primary' },
      onOk: async () => {
        try {
          await collectSpecimen({ requestId: exam.id, specimenType: 'BLOOD', collectionPerson: '当前技师' });
          message.success('标本采集成功，条码已生成');
          await load(exam.examType);
          await loadSpecimens();
          loadCritical();
        } catch (e) {
          message.error(e instanceof Error ? e.message : '采集失败');
        }
      },
    });
  };

  const onReceive = async (specimenId: number) => {
    try {
      await receiveSpecimen(specimenId, '当前技师');
      message.success('核收成功');
      loadSpecimens();
    } catch (e) { message.error(e instanceof Error ? e.message : '核收失败'); }
  };

  const onReject = (specimenId: number) => {
    let reason = '';
    Modal.confirm({
      title: '退回标本',
      content: (
        <Input.TextArea
          rows={2}
          placeholder="退回原因：溶血 / 凝血 / 样本量不足..."
          onChange={(e) => { reason = e.target.value; }}
        />
      ),
      okText: '确认退回',
      okButtonProps: { danger: true },
      onOk: async () => {
        if (!reason.trim()) { message.warning('请填写退回原因'); return Promise.reject(); }
        try {
          await rejectSpecimen(specimenId, reason.trim());
          message.success('标本已退回');
          loadSpecimens();
        } catch (e) { message.error(e instanceof Error ? e.message : '退回失败'); }
      },
    });
  };

  // === 操作：结果 ===
  const onGenerate = async () => {
    if (!resultRequestId) return;
    setGenerating(true);
    try {
      const r = await generateResults(resultRequestId);
      message.success(`仪器生成 ${r.length} 项结果（含危急值 ${r.filter(x => x.isCritical).length} 项）`);
      setResults(r);
      loadCritical();
    } catch (e) { message.error(e instanceof Error ? e.message : '生成失败'); }
    finally { setGenerating(false); }
  };

  const onRelease = async () => {
    if (!resultRequestId) return;
    setReleasing(true);
    try {
      await releaseRequestResults(resultRequestId);
      message.success('报告已发布，推送至临床医生站');
      load('LIS');
      loadResults(resultRequestId);
    } catch (e) { message.error(e instanceof Error ? e.message : '发布失败'); }
    finally { setReleasing(false); }
  };

  const onNotifyCritical = async (id: number) => {
    try {
      const r = await notifyCritical(id);
      message.success(`通知已发送：${r.testItem} = ${r.value}（${r.patientName}）`);
      loadCritical();
    } catch (e) { message.error(e instanceof Error ? e.message : '发送失败'); }
  };

  // === 报告书写（PACS/ECG 共用） ===
  const openReport = (exam: ExamRequest) => {
    if (exam.examType === 'LIS') {
      // LIS → 跳到结果子标签
      setResultRequestId(exam.id);
      setLisSubTab('result');
      message.info(`已跳转到【检验结果】子标签查看 ${exam.examNo}`);
      return;
    }
    setReportTarget(exam);
    setAiResult(null);
    setAiHr(null);
    setAiHint('');
    form.resetFields();
  };

  const onAiEcg = async () => {
    if (!reportTarget) return;
    setAiLoading(true);
    try {
      const r = await aiEcg({ patientId: reportTarget.patientId, heartRate: aiHr ?? undefined, waveformHint: aiHint || undefined });
      setAiResult(r);
      form.setFieldsValue({
        reportText: `节律：${r.rhythm}；心率：${r.heartRate} 次/分。\n所见：${r.findings.join('；')}。`,
        reportConclusion: r.diagnosis,
      });
      message.success('AI 判读完成，已填充报告（供医师修订）');
    } catch { message.info('AI 服务未连接，请人工书写报告'); }
    finally { setAiLoading(false); }
  };

  const onSubmitReport = async () => {
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      if (!reportTarget || reportTarget.id < 0) {
        message.success('演示模式：报告已生成（未落库）');
        setReportTarget(null); return;
      }
      await submitExamReport(reportTarget.id, values);
      message.success(`报告已发布：${reportTarget.examNo}，已推送至临床医生站`);
      setReportTarget(null);
      load(activeType);
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '提交失败');
    } finally { setSubmitting(false); }
  };

  // === 表格列 ===
  const examCols = [
    { title: '申请号', dataIndex: 'examNo', key: 'no' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    { title: '项目', dataIndex: 'itemName', key: 'item' },
    { title: '临床备注', dataIndex: 'clinicalNote', key: 'note', render: (v?: string) => v ?? '-' },
    {
      title: '状态', dataIndex: 'status', key: 'status',
      render: (s: string) => <Tag color={examStatusColor(s)}>{examStatusLabel(s)}</Tag>,
    },
    {
      title: '操作', key: 'action',
      render: (_: unknown, exam: ExamRequest) => (
        <Space>
          {exam.examType === 'LIS' && exam.status === 'ORDERED' && (
            <Button size="small" onClick={() => onCollect(exam)}>采集标本</Button>
          )}
          <Button type="primary" size="small" onClick={() => openReport(exam)}>
            {exam.examType === 'LIS' ? '查看结果' : '书写报告'}
          </Button>
        </Space>
      ),
    },
  ];

  const specimenCols = useMemo(() => [
    { title: '标本号', dataIndex: 'specimenCode', key: 'code' },
    { title: '患者', dataIndex: 'patientName', key: 'patient', render: (v?: string) => v ?? '-' },
    { title: '检验项目', dataIndex: 'itemName', key: 'item', render: (v?: string) => v ?? '-' },
    { title: '标本类型', dataIndex: 'specimenType', key: 'type', render: (t: string) => ({ BLOOD: '血液', URINE: '尿液', STOOL: '粪便', CSF: '脑脊液', SPUTUM: '痰液', OTHER: '其他' }[t] ?? t) },
    { title: '采集时间', dataIndex: 'collectionTime', key: 'ctime', render: (v?: string) => v ? v.replace('T', ' ').slice(0, 16) : '-' },
    { title: '采集人', dataIndex: 'collectionPerson', key: 'cp', render: (v?: string) => v ?? '-' },
    {
      title: '状态', dataIndex: 'status', key: 'status',
      render: (s: string) => {
        const info = specimenStatusLabel[s] ?? { label: s, color: 'default' };
        return <Tag color={info.color}>{info.label}</Tag>;
      },
    },
    {
      title: '操作', key: 'action', width: 180,
      render: (_: unknown, s: LabSpecimen) => {
        if (s.status === 'COLLECTED') return <Button size="small" type="primary" onClick={() => onReceive(s.id)}>核收</Button>;
        if (s.status === 'RECEIVED') return (
          <Space size={4}>
            <Button size="small" onClick={() => onReceive(s.id)}>核收(已核收)</Button>
            <Button size="small" danger onClick={() => onReject(s.id)}>退回</Button>
          </Space>
        );
        if (s.status === 'REJECTED') return <Text type="danger" style={{ fontSize: 12 }}>原因：{s.rejectReason}</Text>;
        return <Tag color="default">-</Tag>;
      },
    },
  ], []);

  const resultCols = useMemo(() => [
    { title: '检验项目', dataIndex: 'testItem', key: 'item', width: 180 },
    {
      title: '结果', key: 'value', width: 120,
      render: (_: unknown, r: LabResult) => {
        const flag = r.flag ?? '';
        const color = r.isCritical ? '#ff4d4f' : (flag === 'H' ? '#faad14' : flag === 'L' ? '#faad14' : '#000');
        const bg = r.isCritical ? '#fff1f0' : undefined;
        return (
          <span style={{ color, background: bg, padding: r.isCritical ? '2px 8px' : 0, borderRadius: 4, fontWeight: r.isCritical ? 'bold' : 'normal' }}>
            {r.resultValue}{flag && <span style={{ marginLeft: 4 }}>{flag}</span>}
          </span>
        );
      },
    },
    { title: '单位', dataIndex: 'unit', key: 'unit', width: 80 },
    { title: '参考范围', dataIndex: 'referenceRange', key: 'ref', width: 150 },
    { title: '状态', key: 'status', width: 100,
      render: (_: unknown, r: LabResult) => {
        if (r.isCritical) return <Tag color="red">⚠ 危急值</Tag>;
        const info = resultStatusLabel[r.status] ?? { label: r.status, color: 'default' };
        return <Tag color={info.color}>{info.label}</Tag>;
      },
    },
    { title: '操作人', dataIndex: 'resultBy', key: 'rb', width: 120, render: (v?: string) => v ?? '-' },
  ], []);

  // ============ 渲染 ============

  // 顶级 Tab（PACS/ECG 简化版；LIS 深度增强）
  const topTabItems = [
    {
      key: 'LIS',
      label: typeText.LIS,
      children: (
        <div>
          {/* 危急值红色报警条 */}
          {criticalList.length > 0 && (
            <Alert
              type="error"
              showIcon
              closable
              icon={<WarningOutlined />}
              message={
                <Space>
                  <Text strong style={{ color: '#cf1322' }}>⚠ 有 {criticalList.length} 项危急值待处理！</Text>
                  <a onClick={() => setLisSubTab('result')}>点击查看并发送通知 →</a>
                </Space>
              }
              style={{ marginBottom: 12, border: '2px solid #ff7875' }}
            />
          )}

          {/* LIS 内部子标签 */}
          <Tabs
            activeKey={lisSubTab}
            onChange={setLisSubTab}
            size="small"
            items={[
              // ===== 子标签 1：检验申请 =====
              {
                key: 'apply',
                label: '📋 检验申请',
                children: (
                  <Table
                    rowKey="id"
                    size="small"
                    loading={loading}
                    columns={examCols}
                    dataSource={data}
                    pagination={false}
                    locale={{ emptyText: '暂无检验申请（ORDERED/待执行）' }}
                  />
                ),
              },
              // ===== 子标签 2：标本管理 =====
              {
                key: 'specimen',
                label: (
                  <Badge count={specimens.filter(s => s.status === 'COLLECTED').length || null} offset={[6, -2]}>
                    🧪 标本管理
                  </Badge>
                ),
                children: (
                  <div>
                    <div style={{ marginBottom: 12, display: 'flex', gap: 12, alignItems: 'center' }}>
                      <Text type="secondary">状态筛选：</Text>
                      <Segmented
                        value={specimenFilter ?? 'ALL'}
                        onChange={(v) => setSpecimenFilter(v === 'ALL' ? null : v as string)}
                        options={[
                          { label: '全部', value: 'ALL' },
                          { label: '已采集', value: 'COLLECTED' },
                          { label: '已核收', value: 'RECEIVED' },
                          { label: '检测中', value: 'IN_PROGRESS' },
                          { label: '已完成', value: 'COMPLETED' },
                          { label: '已退回', value: 'REJECTED' },
                        ]}
                      />
                      <Button onClick={loadSpecimens} size="small">🔄 刷新</Button>
                    </div>
                    <Table
                      rowKey="id"
                      size="small"
                      columns={specimenCols}
                      dataSource={specimens}
                      pagination={false}
                      locale={{ emptyText: '暂无标本' }}
                    />
                  </div>
                ),
              },
              // ===== 子标签 3：检验结果 =====
              {
                key: 'result',
                label: (
                  <Badge count={criticalList.length || null} offset={[6, -2]}>
                    <span style={{ color: criticalList.length > 0 ? '#cf1322' : undefined }}>📊 检验结果</span>
                  </Badge>
                ),
                children: (
                  <div>
                    {/* 危急值未处理列表 */}
                    {criticalList.length > 0 && (
                      <Card size="small" title="⚠ 危急值待通知" style={{ marginBottom: 12, background: '#fff1f0' }}>
                        <Space wrap>
                          {criticalList.map(c => (
                            <Tag key={c.id} color="red">
                              {c.testItem} = {c.resultValue}{c.unit}
                              <Button
                                size="small"
                                type="link"
                                danger
                                onClick={() => onNotifyCritical(c.id)}
                                style={{ marginLeft: 4 }}
                              >
                                发送通知
                              </Button>
                            </Tag>
                          ))}
                        </Space>
                      </Card>
                    )}

                    {/* 选择申请单 + 操作按钮 */}
                    <div style={{ marginBottom: 12, display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
                      <Text type="secondary">选择申请单：</Text>
                      <select
                        style={{ width: 280, height: 32, padding: '0 8px', borderRadius: 4, border: '1px solid #d9d9d9' }}
                        value={resultRequestId ?? ''}
                        onChange={(e) => setResultRequestId(e.target.value ? Number(e.target.value) : null)}
                      >
                        <option value="">-- 请选择已开单/已核收的 LIS 申请 --</option>
                        {data.map(e => (
                          <option key={e.id} value={e.id}>
                            [{e.examNo}] {e.itemName} - {e.patientName ?? '-'}
                          </option>
                        ))}
                      </select>
                      <Button
                        icon={<ExperimentOutlined />}
                        type="primary"
                        loading={generating}
                        disabled={!resultRequestId}
                        onClick={onGenerate}
                      >
                        ⚡ 模拟仪器生成结果
                      </Button>
                      <Button
                        icon={<FileDoneOutlined />}
                        type="primary"
                        loading={releasing}
                        disabled={!resultRequestId || results.length === 0}
                        onClick={onRelease}
                      >
                        📤 发布报告
                      </Button>
                      <Button onClick={() => resultRequestId && loadResults(resultRequestId)} size="small">🔄 刷新</Button>
                    </div>

                    {/* 结果表格 */}
                    {!resultRequestId ? (
                      <Empty description="请先选择一个检验申请单查看结果" />
                    ) : resultLoading ? (
                      <div style={{ textAlign: 'center', padding: 40 }}><Spin /></div>
                    ) : results.length === 0 ? (
                      <Empty description="暂无结果 → 点击【模拟仪器生成结果】一键生成" />
                    ) : (
                      <>
                        <Table
                          rowKey="id"
                          size="small"
                          columns={resultCols}
                          dataSource={results}
                          pagination={false}
                          bordered
                          rowClassName={(r) => r.isCritical ? 'critical-row' : ''}
                        />
                        <div style={{ marginTop: 12, fontSize: 12, color: '#999' }}>
                          <Text type="secondary">
                            {criticalConfigs.length > 0 && `已加载 ${criticalConfigs.length} 条危急值阈值配置。`}
                            <br />
                            红色背景=危急值（已超出阈值）；黄色 H/L=参考范围外；黑色=正常。
                          </Text>
                        </div>
                      </>
                    )}
                  </div>
                ),
              },
              // ===== 子标签 4：质控图 =====
              {
                key: 'qc',
                label: '📈 质控图',
                children: <QcChart />,
              },
            ]}
          />
        </div>
      ),
    },
    {
      key: 'PACS',
      label: typeText.PACS,
      children: <PacsTab
        data={data} loading={loading} live={live}
        pacsSubTab={pacsSubTab} setPacsSubTab={setPacsSubTab}
        pacsFilter={pacsFilter} setPacsFilter={setPacsFilter}
        selectedPacsId={selectedPacsId} setSelectedPacsId={setSelectedPacsId}
        pacsImages={pacsImages} currentImageIdx={currentImageIdx} setCurrentImageIdx={setCurrentImageIdx}
        wc={wc} setWc={setWc} ww={ww} setWw={setWw}
        templates={templates} setTemplateModalOpen={setTemplateModalOpen}
        uploading={uploading} setUploading={setUploading}
        onOpenReport={(req) => { setReportTarget(req); form.resetFields(); }}
        onRefresh={() => load('PACS')}
      />,
    },
    {
      key: 'ECG',
      label: typeText.ECG,
      children: (
        <Table rowKey="id" size="small" loading={loading} columns={examCols} dataSource={data}
          pagination={false} locale={{ emptyText: '暂无心电申请' }} />
      ),
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        医技工作站
        {activeType === 'LIS' && <Tag color="blue" style={{ marginLeft: 8 }}>LIS 检验增强版 v2</Tag>}
      </Title>
      {!live && (
        <Alert type="warning" showIcon
          message="部分接口未连通，展示演示数据；启动后端后自动加载真实数据。"
          style={{ marginBottom: 16 }} />
      )}

      <Card size="small">
        <Tabs activeKey={activeType} onChange={(k) => setActiveType(k as ExamType)} items={topTabItems} />
      </Card>

      {/* PACS / ECG 报告书写 Modal（LIS 改为走结果子标签流程） */}
      {(activeType === 'PACS' || activeType === 'ECG') && (
        <Modal
          title={`报告书写 · ${reportTarget?.itemName ?? ''}（${reportTarget?.patientName ?? '-'}）`}
          open={!!reportTarget}
          width={720}
          okText="发布报告"
          cancelText="取消"
          confirmLoading={submitting}
          onOk={onSubmitReport}
          onCancel={() => setReportTarget(null)}
        >
          {reportTarget?.examType === 'ECG' && (
            <Card size="small"
              title={<Space><ThunderboltOutlined /> AI 心电辅助判读</Space>}
              style={{ marginBottom: 16, background: '#f6ffed' }}>
              <Paragraph type="secondary" style={{ marginBottom: 8, fontSize: 12 }}>
                录入心率与波形特征，AI 自动判读并填充报告草稿。
              </Paragraph>
              <Space style={{ marginBottom: 8 }} wrap>
                <InputNumber min={30} max={220} placeholder="心率 (bpm)" value={aiHr}
                  onChange={(v) => setAiHr(v ?? null)} addonAfter="bpm" />
                <Input style={{ width: 260 }} placeholder="波形提示" value={aiHint}
                  onChange={(e) => setAiHint(e.target.value)} />
                <Button type="primary" ghost loading={aiLoading} onClick={onAiEcg}>AI 判读</Button>
              </Space>
              {aiResult && (
                <div>
                  <Space wrap style={{ marginBottom: 4 }}>
                    <Tag color="green">{aiResult.rhythm}</Tag>
                    <Tag color="blue">{aiResult.heartRate} bpm</Tag>
                    <Tag color="purple">置信度 {(aiResult.confidence * 100).toFixed(0)}%</Tag>
                  </Space>
                  <Text>{aiResult.findings.join('；')}</Text>
                  <Paragraph type="secondary" style={{ fontSize: 12, marginTop: 4 }}>⚠ {aiResult.disclaimer}</Paragraph>
                </div>
              )}
            </Card>
          )}
          {reportTarget?.examType === 'PACS' && (
            <Card size="small"
              title={<Space><BulbOutlined /> 报告模板库</Space>}
              extra={<Button size="small" onClick={() => setTemplateModalOpen(true)}>浏览全部 4 个模板</Button>}
              style={{ marginBottom: 16, background: '#e6f4ff' }}>
              <Paragraph type="secondary" style={{ marginBottom: 8, fontSize: 12 }}>
                选择影像类型对应的模板，一键填充报告所见与结论。
              </Paragraph>
              <Space wrap>
                {templates.slice(0, 3).map(t => (
                  <Button key={t.name} size="small" onClick={() => {
                    const findings = t.findings.map(f => f.text).join('\n');
                    form.setFieldsValue({ reportText: findings, reportConclusion: t.impression });
                    message.success(`已应用「${t.name}」模板`);
                  }}>
                    <Tag color={modalityText[t.modality]?.color ?? 'blue'}>{t.modality}</Tag>
                    {t.name}
                  </Button>
                ))}
              </Space>
            </Card>
          )}
          <Form form={form} layout="vertical">
            <Form.Item name="reportText" label="报告所见" rules={[{ required: true, message: '请输入报告内容' }]}>
              <TextArea rows={5} placeholder="检查所见 / 检验数据结果" />
            </Form.Item>
            <Form.Item name="reportConclusion" label="报告结论" rules={[{ required: true, message: '请输入结论' }]}>
              <TextArea rows={2} placeholder="诊断意见 / 异常提示" />
            </Form.Item>
          </Form>
        </Modal>
      )}

      {/* PACS 报告模板选择 Modal */}
      <Modal
        title="选择报告模板"
        open={templateModalOpen}
        footer={null}
        width={680}
        onCancel={() => setTemplateModalOpen(false)}
      >
        <List
          dataSource={templates}
          renderItem={(t) => (
            <List.Item
              actions={[
                <Button key="use" type="primary" size="small"
                  onClick={() => {
                    if (!reportTarget) return;
                    const findings = t.findings.map(f => f.text).join('\n');
                    form.setFieldsValue({ reportText: findings, reportConclusion: t.impression });
                    setTemplateModalOpen(false);
                    message.success(`已应用「${t.name}」模板`);
                  }}>
                  使用此模板
                </Button>
              ]}
            >
              <List.Item.Meta
                avatar={<Tag color="blue" style={{ fontSize: 14 }}>{t.modality}</Tag>}
                title={<span style={{ fontWeight: 600 }}>{t.name}</span>}
                description={
                  <div>
                    <div style={{ color: '#666', fontSize: 12, marginBottom: 4 }}>
                      印象：{t.impression}
                    </div>
                    <div style={{ color: '#999', fontSize: 11 }}>
                      所见 {t.findings.length} 条 · 点击"使用此模板"一键填充
                    </div>
                  </div>
                }
              />
            </List.Item>
          )}
        />
      </Modal>
    </div>
  );
}

// ============ PACS 影像增强子组件 ============

interface PacsTabProps {
  data: ExamRequest[];
  loading: boolean;
  live: boolean;
  pacsSubTab: string; setPacsSubTab: (s: string) => void;
  pacsFilter: string; setPacsFilter: (s: string) => void;
  selectedPacsId: number | null; setSelectedPacsId: (id: number | null) => void;
  pacsImages: PacsImage[]; currentImageIdx: number; setCurrentImageIdx: (i: number) => void;
  wc: number; setWc: (n: number) => void; ww: number; setWw: (n: number) => void;
  templates: PacsReportTemplate[]; setTemplateModalOpen: (b: boolean) => void;
  uploading: boolean; setUploading: (b: boolean) => void;
  onOpenReport: (req: ExamRequest) => void;
  onRefresh: () => void;
}

function PacsTab(p: PacsTabProps) {
  const filtered = p.data.filter(e =>
    p.pacsFilter === 'ALL' ? true :
    p.pacsFilter === 'IN_PROGRESS' ? e.status === 'IN_PROGRESS' || e.status === 'ORDERED' :
    e.status === 'REPORTED'
  );

  const selected = p.data.find(e => e.id === p.selectedPacsId);
  const currentImage = p.pacsImages[p.currentImageIdx];

  const handleUpload = async (req: ExamRequest) => {
    Modal.confirm({
      title: '上传影像',
      content: `为「${req.itemName}」生成 4 张伪影像？`,
      onOk: async () => {
        p.setUploading(true);
        try {
          await uploadImages(req.id, 4);
          message.success('影像上传成功');
          p.setSelectedPacsId(req.id);
          p.onRefresh();
        } finally { p.setUploading(false); }
      }
    });
  };

  const columns = [
    { title: '检查号', dataIndex: 'examNo', width: 160 },
    { title: '项目', dataIndex: 'itemName', width: 180 },
    {
      title: '类型', width: 80,
      render: (_: unknown, r: ExamRequest) => {
        const m = r.modality ?? '';
        const info = modalityText[m] ?? { label: m, color: 'default' };
        return <Tag color={info.color}>{info.label}</Tag>;
      }
    },
    { title: '患者', dataIndex: 'patientName', width: 100 },
    {
      title: '状态', width: 100,
      render: (_: unknown, r: ExamRequest) =>
        <Tag color={examStatusColor(r.status)}>{examStatusLabel(r.status)}</Tag>
    },
    {
      title: '影像数', width: 90,
      render: (_: unknown, r: ExamRequest) => {
        const count = pacsImageCount(p.pacsImages, r.id);
        return count > 0 ? <Text strong style={{ color: '#1677ff' }}>{count}</Text> : <Text type="secondary">0</Text>;
      }
    },
    {
      title: '操作', width: 280,
      render: (_: unknown, r: ExamRequest) => (
        <Space size={4} wrap>
          <Button size="small" icon={<EyeOutlined />}
            onClick={() => { p.setSelectedPacsId(r.id); p.setPacsSubTab('view'); }}>
            查看影像
          </Button>
          <Button size="small" icon={<PlusOutlined />} loading={p.uploading}
            onClick={() => handleUpload(r)}>
            上传影像
          </Button>
          {r.status !== 'REPORTED' && (
            <Button size="small" type="primary" ghost icon={<FileDoneOutlined />}
              onClick={() => p.onOpenReport(r)}>
              写报告
            </Button>
          )}
          {r.status === 'REPORTED' && (
            <Button size="small" icon={<BulbOutlined />}
              onClick={() => p.onOpenReport(r)}>
              查看报告
            </Button>
          )}
        </Space>
      )
    },
  ];

  return (
    <div>
      {/* 筛选条 */}
      <Space style={{ marginBottom: 12 }}>
        <Text>状态：</Text>
        <Segmented value={p.pacsFilter} onChange={v => p.setPacsFilter(String(v))}
          options={[
            { label: '全部', value: 'ALL' },
            { label: '待报告', value: 'IN_PROGRESS' },
            { label: '已报告', value: 'REPORTED' },
          ]}
        />
        {p.live && <Tag color="green">● 已连接 PACS</Tag>}
        <Text type="secondary">共 {filtered.length} 条</Text>
      </Space>

      <Tabs
        activeKey={p.pacsSubTab}
        onChange={p.setPacsSubTab}
        items={[
          {
            key: 'list',
            label: '📋 检查列表',
            children: (
              <Table rowKey="id" size="small" loading={p.loading}
                columns={columns} dataSource={filtered}
                pagination={false} locale={{ emptyText: '暂无影像申请' }}
                rowClassName={(r: ExamRequest) => r.id === p.selectedPacsId ? 'ant-table-row-selected' : ''}
                onRow={(r: ExamRequest) => ({
                  onClick: () => p.setSelectedPacsId(r.id),
                  style: { cursor: 'pointer' }
                })}
              />
            )
          },
          {
            key: 'view',
            label: '🖼️ 影像调阅',
            children: (
              <Spin spinning={p.loading}>
                {!selected ? (
                  <Empty description="请先在「检查列表」中选择一个申请单" />
                ) : (
                  <div style={{ display: 'flex', gap: 12, height: 520 }}>
                    {/* 左侧缩略图 */}
                    <div style={{ width: 140, overflowY: 'auto', borderRight: '1px solid #eee', paddingRight: 8 }}>
                      <div style={{ fontSize: 12, color: '#666', marginBottom: 8, fontWeight: 600 }}>
                        {p.pacsImages.length} 帧影像
                      </div>
                      {p.pacsImages.length === 0 ? (
                        <Empty description="暂无影像，请先上传" />
                      ) : (
                        p.pacsImages.map((img, idx) => (
                          <div key={img.id}
                            onClick={() => p.setCurrentImageIdx(idx)}
                            style={{
                              cursor: 'pointer',
                              padding: 2,
                              border: idx === p.currentImageIdx ? '2px solid #1677ff' : '2px solid transparent',
                              borderRadius: 4,
                              marginBottom: 4
                            }}>
                            {img.thumbBase64 && (
                              <img src={img.thumbBase64} alt=""
                                style={{ width: '100%', height: 90, objectFit: 'cover', background: '#000', display: 'block' }} />
                            )}
                            <div style={{ fontSize: 10, color: '#999', textAlign: 'center' }}>
                              #{img.instanceNo}
                            </div>
                          </div>
                        ))
                      )}
                    </div>

                    {/* 右侧大图预览 */}
                    <div style={{ flex: 1, display: 'flex', flexDirection: 'column' }}>
                      {/* 工具栏 */}
                      <Card size="small" style={{ marginBottom: 8 }} bodyStyle={{ padding: '8px 12px' }}>
                        <Space wrap size="middle">
                          <Tag color="blue">{selected.modality ?? '?'}</Tag>
                          <Text strong>{selected.itemName}</Text>
                          <Divider type="vertical" />
                          <Text type="secondary">
                            Study: {selected.studyUid?.substring(selected.studyUid.length - 12) ?? '-'}
                          </Text>
                          <Divider type="vertical" />
                          {currentImage && (
                            <>
                              <Text type="secondary">Instance #{currentImage.instanceNo}/{p.pacsImages.length}</Text>
                              <Divider type="vertical" />
                              <Space>
                                <Text type="secondary">窗位 WC:</Text>
                                <Slider min={-100} max={500} value={p.wc} onChange={p.setWc} style={{ width: 120 }} />
                                <Text strong>{p.wc}</Text>
                              </Space>
                              <Space>
                                <Text type="secondary">窗宽 WW:</Text>
                                <Slider min={100} max={2000} value={p.ww} onChange={p.setWw} style={{ width: 120 }} />
                                <Text strong>{p.ww}</Text>
                              </Space>
                            </>
                          )}
                        </Space>
                      </Card>

                      {/* 影像展示区 */}
                      <div style={{
                        flex: 1,
                        background: '#000',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        borderRadius: 4,
                        overflow: 'hidden'
                      }}>
                        {currentImage?.imageBase64 ? (
                          <Image preview={false} src={currentImage.imageBase64}
                            style={{ maxHeight: '100%', maxWidth: '100%', objectFit: 'contain' }} />
                        ) : (
                          <Empty description="暂无影像数据" style={{ color: '#fff' }} />
                        )}
                      </div>

                      {/* 底部信息条 */}
                      <div style={{
                        background: '#1a1a1a', color: '#888',
                        padding: '6px 12px', fontSize: 11,
                        display: 'flex', justifyContent: 'space-between'
                      }}>
                        <span>PATIENT: {selected.patientName ?? '-'} | {selected.itemName}</span>
                        <span>WC:{p.wc} WW:{p.ww} | {currentImage?.width ?? 0}×{currentImage?.height ?? 0}</span>
                      </div>
                    </div>
                  </div>
                )}
              </Spin>
            )
          },
          {
            key: 'report',
            label: '📝 结构化报告',
            children: (
              <Card size="small" title="结构化影像报告编辑器" extra={
                <Button icon={<BulbOutlined />} onClick={() => {
                  p.onOpenReport(selected!);
                  // 让 ExamStation 的 Modal 里能看到模板按钮
                  setTimeout(() => {
                    // 触发 ExamStation 里的模板 Modal（需要在 Modal 里加按钮）
                    // 这里先简化：打开 Modal 后用户手动点模板
                  }, 100);
                }} disabled={!selected}>
                  在报告书写窗口中编辑（含模板）
                </Button>
              }>
                {!selected ? (
                  <Empty description="请先选择一个影像申请" />
                ) : (
                  <div>
                    <Descriptions column={2} size="small" bordered style={{ marginBottom: 16 }}>
                      <Descriptions.Item label="检查号">{selected.examNo}</Descriptions.Item>
                      <Descriptions.Item label="项目">{selected.itemName}</Descriptions.Item>
                      <Descriptions.Item label="类型">
                        <Tag color={modalityText[selected.modality ?? '']?.color ?? 'default'}>
                          {selected.modality ?? '-'}
                        </Tag>
                      </Descriptions.Item>
                      <Descriptions.Item label="部位">{selected.bodyPart ?? '-'}</Descriptions.Item>
                      <Descriptions.Item label="患者">{selected.patientName ?? '-'}</Descriptions.Item>
                      <Descriptions.Item label="状态">
                        <Tag color={examStatusColor(selected.status)}>{examStatusLabel(selected.status)}</Tag>
                      </Descriptions.Item>
                    </Descriptions>

                    {selected.structuredReport && (() => {
                      try {
                        const sr = JSON.parse(selected.structuredReport);
                        return (
                          <Card size="small" title="已保存的结构化报告" style={{ marginBottom: 16, background: '#fafafa' }}>
                            {sr.findings && (
                              <div style={{ marginBottom: 12 }}>
                                <div style={{ fontWeight: 600, color: '#333', marginBottom: 4 }}>📋 影像所见</div>
                                <Text style={{ whiteSpace: 'pre-wrap' }}>{sr.findings}</Text>
                              </div>
                            )}
                            {sr.impression && (
                              <div style={{ marginBottom: 12 }}>
                                <div style={{ fontWeight: 600, color: '#333', marginBottom: 4 }}>🎯 印象/结论</div>
                                <Text strong style={{ color: '#1677ff' }}>{sr.impression}</Text>
                              </div>
                            )}
                            {sr.techNote && (
                              <div>
                                <div style={{ fontWeight: 600, color: '#333', marginBottom: 4 }}>⚙️ 技术注释</div>
                                <Text type="secondary">{sr.techNote}</Text>
                              </div>
                            )}
                          </Card>
                        );
                      } catch { return null; }
                    })()}

                    {selected.reportText && !selected.structuredReport && (
                      <div style={{ whiteSpace: 'pre-wrap', background: '#f5f5f5', padding: 16, borderRadius: 4 }}>
                        {selected.reportText}
                      </div>
                    )}

                    {selected.status !== 'REPORTED' && (
                      <Alert type="info" showIcon message="该申请尚未出报告，点击上方按钮打开报告书写窗口" style={{ marginTop: 12 }} />
                    )}
                  </div>
                )}
              </Card>
            )
          }
        ]}
      />
    </div>
  );
}

function pacsImageCount(imgs: PacsImage[], requestId: number): number {
  return imgs.filter(i => i.requestId === requestId).length;
}

// 用 require 避免顶部 import（Descriptions）
// 但我们已经加了 import，所以直接用

// ============ 辅助函数 ============
function examStatusLabel(s: string): string {
  const map: Record<string, string> = {
    ORDERED: '待执行', COLLECTED: '已采集', RECEIVED: '已核收',
    IN_PROGRESS: '检测中', REPORTED: '已出报告', CANCELLED: '已取消',
  };
  return map[s] ?? s;
}
function examStatusColor(s: string): string {
  const map: Record<string, string> = {
    ORDERED: 'processing', COLLECTED: 'blue', RECEIVED: 'cyan',
    IN_PROGRESS: 'geekblue', REPORTED: 'green', CANCELLED: 'default',
  };
  return map[s] ?? 'default';
}
