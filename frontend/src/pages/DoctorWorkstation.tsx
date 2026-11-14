import { useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Divider,
  Drawer,
  Form,
  Input,
  InputNumber,
  List,
  message,
  Modal,
  Row,
  Select,
  Space,
  Spin,
  Tag,
  Typography,
} from 'antd';
import {
  ExperimentOutlined,
  FileDoneOutlined,
  FileTextOutlined,
  MedicineBoxOutlined,
  PlayCircleOutlined,
  PlusOutlined,
  RobotOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons';
import { api } from '../api/client';
import { startVisit, saveEmr, listEmrTemplates, aiDraft as aiDraftApi, renderEmrTemplate } from '../api/emr';
import type { EmrTemplate } from '../api/emr';
import { mockAppointments } from '../api/mock';
import { aiDiagnosis, aiEcgPredict, aiGenerateMedicalRecord, agentChat } from '../api/ai';
import type { AiDiagnosis, EcgPredictResponse, MedicalRecordGenerateResponse } from '../api/ai';
import { createExam, createPrescription, listDrugs } from '../api/his';
import { checkAll, type DrugCheckResult } from '../api/drugCheck';
import { currentUser } from '../api/auth';
import type { Appointment, Drug, EmrIssue, ExamType, Prescription, Visit } from '../api/types';

const { TextArea } = Input;
const { Title, Paragraph, Text } = Typography;

// 当前登录用户的医生身份（演示兜底为「张伟」）
const user = currentUser();
const DOCTOR_ID = user?.doctorId ?? 1;
const DOCTOR_NAME = user?.name ?? '演示医生';

/** 检查/检验项目目录（Phase 3 静态价表，后续接收费价表） */
const EXAM_ITEMS: Record<ExamType, { name: string; fee: number }[]> = {
  LIS: [
    { name: '血常规（五分类）', fee: 25 },
    { name: '尿常规', fee: 15 },
    { name: '肝功能（ALT/AST）', fee: 45 },
    { name: '肾功能', fee: 35 },
    { name: '血脂四项', fee: 40 },
    { name: 'C反应蛋白（CRP）', fee: 30 },
    { name: '甲状腺功能五项', fee: 120 },
  ],
  PACS: [
    { name: '胸部正位 DR', fee: 120 },
    { name: '胸部 CT（平扫）', fee: 350 },
    { name: '头颅 CT（平扫）', fee: 300 },
    { name: '颈椎正侧位 X 线', fee: 140 },
  ],
  ECG: [
    { name: '十二导联常规心电图', fee: 40 },
    { name: '24小时动态心电图（Holter）', fee: 180 },
  ],
};

const fallbackDiagnosis: AiDiagnosis = {
  requestId: 'mock-demo',
  top3: [
    {
      diagnosis: '急性上呼吸道感染',
      icd10: 'J00.x',
      probability: 0.62,
      evidence: ['主诉咽痛咳嗽', '病程3天，无高热'],
    },
    { diagnosis: '急性咽炎', icd10: 'J02.9', probability: 0.21, evidence: ['咽部充血描述'] },
    { diagnosis: '过敏性鼻炎', icd10: 'J30.9', probability: 0.1, evidence: ['打喷嚏、流涕'] },
  ],
  disclaimer: '本结果为 AI 辅助参考，不作为诊断依据，请结合临床判断。',
};

const slotText = (s: string) => (s === 'MORNING' ? '上午' : '下午');

const severityColor: Record<string, string> = {
  HIGH: 'red',
  MEDIUM: 'orange',
  LOW: 'gold',
};
const typeText: Record<string, string> = {
  COMPLETENESS: '完整性',
  TERMINOLOGY: '术语规范',
  LOGIC: '逻辑',
};

/**
 * 医生工作台（Phase 2）：今日待诊 → 接诊 → 病历书写（AI 质控）→ 保存。
 */
export default function DoctorWorkstation() {
  // 今日待诊列表
  const [todayList, setTodayList] = useState<Appointment[]>(mockAppointments);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);
  const [selected, setSelected] = useState<Appointment | null>(null);

  // 接诊
  const [visit, setVisit] = useState<Visit | null>(null);
  const [starting, setStarting] = useState(false);

  // 病历表单
  const [form] = Form.useForm();
  const [saving, setSaving] = useState(false);
  const [qcIssues, setQcIssues] = useState<EmrIssue[] | null>(null);
  const [qcScore, setQcScore] = useState<number | null>(null);

  // AI 诊断辅助
  const [aiComplaint, setAiComplaint] = useState('');
  const [aiFindings, setAiFindings] = useState('');
  const [aiLoading, setAiLoading] = useState(false);
  const [aiResult, setAiResult] = useState<AiDiagnosis | null>(null);

  // AI 心电判读（FastAPI 双分支神经网络）
  const [ecgLoading, setEcgLoading] = useState(false);
  const [ecgModalOpen, setEcgModalOpen] = useState(false);
  const [ecgResult, setEcgResult] = useState<EcgPredictResponse | null>(null);
  const [ecgFilePath, setEcgFilePath] = useState(
    'D:/paper/paper1/dataset/ptb-xl-a-large-publicly-available-electrocardiography-dataset-1.0.3/signals_npy/1.npy'
  );

  // AI 病历生成
  const [mrGenerating, setMrGenerating] = useState(false);
  const [mrResult, setMrResult] = useState<MedicalRecordGenerateResponse | null>(null);
  const [mrModalOpen, setMrModalOpen] = useState(false);

  // 多智能体 AI 助手
  const [agentDrawerOpen, setAgentDrawerOpen] = useState(false);
  const [agentInput, setAgentInput] = useState('');
  const [agentOutput, setAgentOutput] = useState('');
  const [agentIntent, setAgentIntent] = useState('');
  const [agentLoading, setAgentLoading] = useState(false);

  // 病历模板
  const [emrTemplates, setEmrTemplates] = useState<EmrTemplate[]>([]);
  const [selectedTpl, setSelectedTpl] = useState<number | undefined>(undefined);

  // 开处方
  const [rxOpen, setRxOpen] = useState(false);
  const [rxForm] = Form.useForm();
  const [drugs, setDrugs] = useState<Drug[]>([]);
  const [rxSaving, setRxSaving] = useState(false);
  const [rxResult, setRxResult] = useState<Prescription | null>(null);
  const [drugCheckResult, setDrugCheckResult] = useState<DrugCheckResult | null>(null);
  const [acknowledgedRisk, setAcknowledgedRisk] = useState(false);

  // 开检查/检验
  const [examOpen, setExamOpen] = useState(false);
  const [examForm] = Form.useForm();
  const [examSaving, setExamSaving] = useState(false);

  const loadToday = async () => {
    setLoading(true);
    try {
      const data = await api.get<Appointment[]>('/appointments/today', {
        doctorId: DOCTOR_ID,
        status: 'BOOKED',
      });
      setTodayList(data);
      setLive(true);
    } catch {
      setTodayList(mockAppointments);
      setLive(false);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadToday();
    listEmrTemplates()
      .then((ts) => setEmrTemplates(ts))
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  /** 填充模板：把主诉/现病史/诊断/查体等映射到模板字段 → 渲染 → 填入病历表单 */
  const fillTemplate = async () => {
    if (!selectedTpl) {
      message.warning('请先选择病历模板');
      return;
    }
    const cur = form.getFieldsValue();
    const tpl = emrTemplates.find((t) => t.id === selectedTpl);
    if (!tpl) return;
    // 根据模板 contentTemplate 反推需要哪些字段，直接用 form 当前值 + 模板占位符渲染
    const values: Record<string, string> = {};
    values.chiefComplaint = cur.chiefComplaint ?? '';
    values.presentIllness = cur.presentIllness ?? '';
    values.pastHistory = cur.pastHistory ?? '';
    values.familyHistory = '';
    values.examFindings = cur.physicalExam ?? '';
    values.auxiliaryExam = '';
    values.diagnosis = cur.diagnosis ?? '';
    values.plan = cur.plan ?? '';
    values.admissionDiagnosis = cur.diagnosis ?? '';
    values.admissionPlan = cur.plan ?? '';
    values.caseSummary = [cur.chiefComplaint, cur.presentIllness].filter(Boolean).join('；');
    values.analysis = '';
    values.todayProgress = cur.chiefComplaint ?? '';
    values.exam = cur.physicalExam ?? '';
    values.treatment = cur.presentIllness ?? '';
    values.dischargeDiagnosis = cur.diagnosis ?? '';
    values.dischargePlan = cur.plan ?? '';
    values.admissionSummary = [cur.chiefComplaint, cur.presentIllness].filter(Boolean).join('；');
    values.followUp = '';
    try {
      const rendered = await renderEmrTemplate(selectedTpl, values);
      // 把渲染后的全文填到 presentIllness 里（相当于生成一段格式化病历）
      form.setFieldsValue({ presentIllness: rendered });
      message.success(`已按模板「${tpl.name}」生成病历草稿，可继续编辑`);
    } catch {
      message.error('模板渲染失败');
    }
  };

  /** AI 现病史草稿：基于主诉 + 诊断生成 */
  const handleAiDraft = async () => {
    const cur = form.getFieldsValue();
    if (!cur.chiefComplaint) {
      message.warning('请先填写主诉');
      return;
    }
    try {
      const draft = await aiDraftApi(cur.chiefComplaint, cur.diagnosis ?? '');
      // 如果 presentIllness 为空则直接填入，否则追加
      const existing = cur.presentIllness ?? '';
      const merged = existing.trim() ? `${existing}\n\n${draft}` : draft;
      form.setFieldsValue({ presentIllness: merged });
      message.success('AI 草稿已填入现病史，请核对修改');
    } catch {
      message.error('AI 草稿生成失败');
    }
  };

  const onSelect = (appt: Appointment) => {
    setSelected(appt);
    setVisit(null);
    setQcIssues(null);
    setQcScore(null);
    form.resetFields();
    setAiComplaint('');
    // 同步患者 ECG 文件路径到输入框（后端通过 Appointment.ecgFilePath 瞬时字段返回）
    if (appt.ecgFilePath) {
      setEcgFilePath(appt.ecgFilePath);
    }
  };

  const onStartVisit = async () => {
    if (!selected) return;
    setStarting(true);
    try {
      const v = await startVisit(selected.id);
      setVisit(v);
      message.success(`已接诊：${v.visitNo}`);
    } catch (e) {
      // 后端不可用时模拟本地就诊（仅演示）
      const v: Visit = {
        id: -1,
        visitNo: 'V-MOCK-DEMO',
        appointmentId: selected.id,
        patientId: selected.patientId,
        patientName: selected.patientName,
        doctorId: selected.doctorId,
        doctorName: selected.doctorName,
        deptId: selected.deptId,
        deptName: selected.deptName,
        visitType: 'OUTPATIENT',
        status: 'IN_PROGRESS',
        startedAt: new Date().toISOString(),
        endedAt: null,
        createdAt: new Date().toISOString(),
      };
      setVisit(v);
      message.info('后端未连接，进入演示模式书写病历');
    } finally {
      setStarting(false);
    }
  };

  const onAiDiagnose = async () => {
    if (!aiComplaint.trim()) {
      message.warning('请输入患者主诉');
      return;
    }
    setAiLoading(true);
    try {
      const r = await aiDiagnosis({ chiefComplaint: aiComplaint, examFindings: aiFindings });
      setAiResult(r);
    } catch {
      setAiResult(fallbackDiagnosis);
      message.info('AI 服务未连接，展示演示结果');
    } finally {
      setAiLoading(false);
    }
  };

  const adoptDiagnosis = (d: string) => {
    form.setFieldsValue({ diagnosis: `${d}` });
    message.success('已采纳到诊断栏');
  };

  /** AI 心电判读：调用 FastAPI 双分支神经网络（通过 Spring Boot AIController 转发） */
  const handleEcgPredict = async () => {
    if (!selected) {
      message.warning('请先选择一位患者');
      return;
    }
    if (!ecgFilePath.trim()) {
      message.warning('请输入心电图 .npy 文件的绝对路径');
      return;
    }
    setEcgLoading(true);
    setEcgResult(null);
    try {
      const data = await aiEcgPredict(ecgFilePath.trim());
      if (data.status === 'error') {
        message.error(data.message || 'AI 心电判读失败');
        return;
      }
      setEcgResult(data);
      setEcgModalOpen(true);
    } catch (err: any) {
      const msg = err?.message || 'AI 服务调用失败，请确认 ai-service 已启动';
      message.error(msg);
    } finally {
      setEcgLoading(false);
    }
  };

  /** AI 病历生成：调用 FastAPI 规则引擎 / DeepSeek LLM */
  const handleGenerateMR = async () => {
    const cur = form.getFieldsValue();
    if (!cur.chiefComplaint || cur.chiefComplaint.trim().length < 2) {
      message.warning('请先填写主诉（至少 2 个字符）');
      return;
    }
    setMrGenerating(true);
    setMrResult(null);
    try {
      const data = await aiGenerateMedicalRecord({
        patientName: selected?.patientName,
        age: '',
        gender: '',
        chiefComplaint: cur.chiefComplaint,
        presentIllness: cur.presentIllness ?? '',
        physicalExam: cur.physicalExam ?? '',
      });
      if (data.status === 'error') {
        message.error(data.message || 'AI 病历生成失败');
        return;
      }
      setMrResult(data);
      setMrModalOpen(true);
      if (data.mode === 'llm_deepseek') {
        message.success('AI 病历草稿已生成（DeepSeek LLM）');
      } else if (data.mode === 'rule_engine') {
        message.info('AI 病历草稿已生成（规则引擎）');
      }
    } catch (err: any) {
      message.error(err?.message || 'AI 服务调用失败');
    } finally {
      setMrGenerating(false);
    }
  };

  /** 多智能体对话：调用 LangGraph Supervisor */
  const handleAgentChat = async () => {
    if (!agentInput.trim()) return;
    setAgentLoading(true);
    setAgentOutput('');
    try {
      const data = await agentChat(agentInput.trim());
      setAgentOutput(data.output || '（无输出）');
      setAgentIntent(data.intent || 'unknown');
    } catch (err: any) {
      message.error(err?.message || '多智能体服务调用失败');
      setAgentOutput('调用失败，请确认多智能体服务（端口 8001）已启动。');
      setAgentIntent('');
    } finally {
      setAgentLoading(false);
    }
  };

  const onSaveEmr = async () => {
    try {
      const values = await form.validateFields();
      setSaving(true);
      if (!visit || visit.id === -1) {
        // 演示模式：模拟质控结果
        setQcScore(85);
        setQcIssues([
          {
            type: 'COMPLETENESS',
            severity: 'MEDIUM',
            field: '既往史',
            message: '演示模式：建议补充既往史',
          },
        ]);
        message.success('演示模式：病历已生成（未落库）');
        return;
      }
      const record = await saveEmr({ visitId: visit.id, ...values });
      setQcScore(record.aiQcScore);
      setQcIssues(record.aiIssues ?? []);
      message.success(`病历已保存：${record.recordNo}`);
      loadToday();
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return; // 表单校验错误
      message.error(e instanceof Error ? e.message : '保存失败');
    } finally {
      setSaving(false);
    }
  };

  const showQcModal = () => {
    if (qcIssues === null) return;
    Modal.info({
      title: `AI 病历质控报告 · 评分 ${qcScore}`,
      width: 560,
      content:
        qcIssues.length === 0 ? (
          <Paragraph style={{ marginTop: 12 }}>未发现质控问题，病历书写规范。</Paragraph>
        ) : (
          <List
            style={{ marginTop: 12 }}
            size="small"
            dataSource={qcIssues}
            renderItem={(it) => (
              <List.Item>
                <Space direction="vertical" size={2}>
                  <Space>
                    <Tag color={severityColor[it.severity] ?? 'default'}>
                      {typeText[it.type] ?? it.type}
                    </Tag>
                    <Text strong>{it.field}</Text>
                    <Text type="secondary">{it.message}</Text>
                  </Space>
                  {it.suggestion && <Text type="warning">建议：{it.suggestion}</Text>}
                </Space>
              </List.Item>
            )}
          />
        ),
    });
  };

  // ---------- 开处方 ----------
  const openPrescription = async () => {
    setRxResult(null);
    setDrugCheckResult(null);
    setAcknowledgedRisk(false);
    setRxOpen(true);
    if (drugs.length === 0) {
      try {
        setDrugs(await listDrugs());
      } catch {
        message.info('药品目录加载失败（后端未连接）');
      }
    }
  };

  /** 触发合理用药审核：收集表单里选中的药品 + 日剂量（如果填了） */
  const runDrugCheck = async () => {
    const items = rxForm.getFieldValue('items');
    if (!items || items.length === 0) {
      setDrugCheckResult(null);
      return;
    }
    const checkItems = (items as any[])
      .filter((it) => it?.drugId)
      .map((it) => ({ drugId: it.drugId as number, dailyDoseMg: it.dailyDoseMg as number | undefined }));
    if (checkItems.length === 0) {
      setDrugCheckResult(null);
      return;
    }
    const pid = visit?.patientId ?? null;
    try {
      const r = await checkAll(pid, checkItems);
      setDrugCheckResult(r);
      if (!r.hasHigh) setAcknowledgedRisk(false);
    } catch {
      // 审核失败不阻断处方
    }
  };

  const onSubmitPrescription = async () => {
    if (!visit) return;
    if (drugCheckResult?.hasHigh && !acknowledgedRisk) {
      message.error('存在 HIGH 级合理用药风险，请先勾选"我已了解风险，确认提交"后方可开具');
      return;
    }
    try {
      const values = await rxForm.validateFields();
      setRxSaving(true);
      if (visit.id === -1) {
        message.info('演示模式：处方已模拟开具');
        setRxOpen(false);
        return;
      }
      const rx = await createPrescription({ visitId: visit.id, items: values.items });
      setRxResult(rx);
      rxForm.resetFields();
      message.success(`处方已开具：${rx.prescriptionNo}`);
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '开方失败');
    } finally {
      setRxSaving(false);
    }
  };

  // ---------- 开检查/检验 ----------
  const onSubmitExam = async () => {
    if (!visit) return;
    try {
      const values = await examForm.validateFields();
      setExamSaving(true);
      if (visit.id === -1) {
        message.info('演示模式：检查/检验已模拟开单');
        setExamOpen(false);
        return;
      }
      const exam = await createExam({
        visitId: visit.id,
        examType: values.examType,
        itemName: values.itemName,
        clinicalNote: values.clinicalNote,
      });
      message.success(`${exam.examType} 申请已开单：${exam.examNo}，已传送至医技工作站`);
      setExamOpen(false);
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return;
      message.error(e instanceof Error ? e.message : '开单失败');
    } finally {
      setExamSaving(false);
    }
  };

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <Title level={3} style={{ margin: 0 }}>
          医生工作台
        </Title>
        <Button type="primary" icon={<RobotOutlined />} onClick={() => setAgentDrawerOpen(true)}>
          AI 智能助手
        </Button>
      </div>
      {!live && (
        <Alert
          type="warning"
          showIcon
          message="后端未连接，展示演示数据；启动后端后自动加载真实今日患者。"
          style={{ marginBottom: 16 }}
        />
      )}

      <Row gutter={16}>
        {/* 左：今日待诊 */}
        <Col xs={24} md={8}>
          <Card
            title="今日待诊患者"
            size="small"
            extra={loading ? <Spin size="small" /> : <Tag color={live ? 'green' : 'orange'}>{live ? '实时' : '演示'}</Tag>}
          >
            <List
              dataSource={todayList}
              locale={{ emptyText: '今日暂无待诊患者' }}
              renderItem={(p) => (
                <List.Item
                  style={{
                    cursor: 'pointer',
                    background: selected?.id === p.id ? '#e6f7ff' : undefined,
                    borderRadius: 6,
                    padding: '8px 12px',
                  }}
                  onClick={() => onSelect(p)}
                >
                  <List.Item.Meta
                    avatar={<MedicineBoxOutlined style={{ fontSize: 20, color: '#1890ff' }} />}
                    title={
                      <Space>
                        <span>{p.patientName ?? `患者#${p.patientId}`}</span>
                        <Tag color="blue">
                          {slotText(p.timeSlot)} 第{p.seqNo}号
                        </Tag>
                      </Space>
                    }
                    description={`${p.deptName ?? '-'} / ${p.doctorName ?? '-'} · ${p.appointmentNo}`}
                  />
                </List.Item>
              )}
            />
          </Card>

          {selected && (
            <Card title="接诊信息" size="small" style={{ marginTop: 16 }}>
              <Descriptions column={1} size="small">
                <Descriptions.Item label="患者">{selected.patientName ?? '-'}</Descriptions.Item>
                <Descriptions.Item label="预约号">{selected.appointmentNo}</Descriptions.Item>
                <Descriptions.Item label="科室/医生">
                  {selected.deptName ?? '-'} / {selected.doctorName ?? '-'}
                </Descriptions.Item>
                <Descriptions.Item label="就诊状态">
                  {visit ? (
                    <Tag color="processing">就诊中 · {visit.visitNo}</Tag>
                  ) : (
                    <Tag>未接诊</Tag>
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="AI心电">
                  {selected.ecgFilePath ? (
                    <Tag color="green">
                      <RobotOutlined style={{ marginRight: 4 }} />
                      已采集 · AI可判读
                    </Tag>
                  ) : (
                    <Tag color="default">无数据</Tag>
                  )}
                </Descriptions.Item>
              </Descriptions>
              {!visit && (
                <Button
                  type="primary"
                  icon={<PlayCircleOutlined />}
                  block
                  loading={starting}
                  onClick={onStartVisit}
                >
                  开始就诊
                </Button>
              )}
            </Card>
          )}
        </Col>

        {/* 右：病历书写 + AI 辅助 */}
        <Col xs={24} md={16}>
          <Card
            title={<><FileTextOutlined /> 门诊病历书写</>}
            size="small"
            extra={
              qcScore !== null && (
                <Space>
                  <Tag color={qcScore >= 90 ? 'green' : qcScore >= 70 ? 'orange' : 'red'}>
                    AI 质控 {qcScore} 分
                  </Tag>
                  <Button size="small" icon={<FileDoneOutlined />} onClick={showQcModal}>
                    查看报告
                  </Button>
                </Space>
              )
            }
          >
            {visit ? (
              <Form form={form} layout="vertical" size="small">
                {/* 病历模板栏 */}
                <Row gutter={12} style={{ marginBottom: 12 }}>
                  <Col flex="auto">
                    <Select
                      placeholder="选择病历模板快速填充（AI 辅助 + 结构化）"
                      allowClear
                      value={selectedTpl}
                      onChange={(v) => setSelectedTpl(v)}
                      options={emrTemplates.map((t) => ({
                        value: t.id,
                        label: `${t.name}`,
                      }))}
                      style={{ width: '100%' }}
                    />
                  </Col>
                  <Col>
                    <Button onClick={fillTemplate} disabled={!selectedTpl}>
                      📄 按模板生成
                    </Button>
                  </Col>
                  <Col>
                    <Button onClick={handleAiDraft} icon={<ThunderboltOutlined />}>
                      AI 辅助现病史
                    </Button>
                  </Col>
                  <Col>
                    <Button
                      type="primary"
                      danger={mrResult?.urgent}
                      icon={<RobotOutlined />}
                      loading={mrGenerating}
                      onClick={handleGenerateMR}
                      disabled={!visit || !form.getFieldValue('chiefComplaint')}
                      title="基于主诉/现病史/查体生成完整病历草稿"
                    >
                      ✨ AI 生成完整病历
                    </Button>
                  </Col>
                </Row>
                <Divider style={{ margin: '4px 0 12px' }} />
                <Form.Item
                  name="chiefComplaint"
                  label="主诉"
                  rules={[{ required: true, message: '请输入主诉' }]}
                >
                  <TextArea rows={2} placeholder="如：咽痛、咳嗽3天，伴低热" maxLength={500} />
                </Form.Item>
                <Form.Item name="presentIllness" label="现病史">
                  <TextArea rows={3} placeholder="起病情况、症状演变、诊治经过等" />
                </Form.Item>
                <Row gutter={12}>
                  <Col xs={24} md={12}>
                    <Form.Item name="pastHistory" label="既往史">
                      <TextArea rows={2} placeholder="慢性病史、手术史、过敏史等" />
                    </Form.Item>
                  </Col>
                  <Col xs={24} md={12}>
                    <Form.Item name="physicalExam" label="查体">
                      <TextArea rows={2} placeholder="生命体征、专科查体所见" />
                    </Form.Item>
                  </Col>
                </Row>
                <Form.Item
                  name="diagnosis"
                  label="诊断"
                  rules={[{ required: true, message: '请输入诊断' }]}
                >
                  <TextArea rows={2} placeholder="如：急性上呼吸道感染 (J00.x)" maxLength={500} />
                </Form.Item>
                <Form.Item name="plan" label="处置计划">
                  <TextArea rows={2} placeholder="用药、检查、复诊建议等" />
                </Form.Item>
                <Space wrap>
                  <Button type="primary" icon={<FileDoneOutlined />} loading={saving} onClick={onSaveEmr}>
                    保存病历（AI 质控）
                  </Button>
                  <Button icon={<MedicineBoxOutlined />} onClick={openPrescription}>
                    开处方
                  </Button>
                  <Button icon={<ExperimentOutlined />} onClick={() => { examForm.resetFields(); setExamOpen(true); }}>
                    开检查/检验
                  </Button>
                  <Button
                    type="primary"
                    ghost
                    icon={<RobotOutlined />}
                    loading={ecgLoading}
                    onClick={handleEcgPredict}
                    title="双分支神经网络 ECG 判读（FastAPI）"
                  >
                    AI 心电判读
                  </Button>
                </Space>
                <Paragraph type="secondary" style={{ marginTop: 8, fontSize: 12 }}>
                  保存时自动提交 AI 病历质控，AI 不可用时不阻断保存；处方自动进行合理用药审核。
                </Paragraph>
                <div style={{ marginTop: 8 }}>
                  <Space.Compact style={{ width: '100%' }}>
                    <Input
                      value={ecgFilePath}
                      onChange={(e) => setEcgFilePath(e.target.value)}
                      placeholder="ECG .npy 文件绝对路径"
                      style={{ flex: 1 }}
                    />
                    <Button
                      type="primary"
                      icon={<RobotOutlined />}
                      loading={ecgLoading}
                      onClick={handleEcgPredict}
                    >
                      AI 判读
                    </Button>
                  </Space.Compact>
                </div>
              </Form>
            ) : (
              <Paragraph type="secondary" style={{ margin: '32px 0', textAlign: 'center' }}>
                请先在左侧选择患者并点击「开始就诊」
              </Paragraph>
            )}
          </Card>

          <Card title={<><ThunderboltOutlined /> AI 辅助诊断</>} size="small" style={{ marginTop: 16 }}>
            <Paragraph>
              <Text type="secondary">输入主诉与查体，AI 推荐 TOP3 可能诊断，可一键采纳到病历。</Text>
            </Paragraph>
            <TextArea
              value={aiComplaint}
              onChange={(e) => setAiComplaint(e.target.value)}
              placeholder="主诉，如：咽痛、咳嗽3天，伴低热"
              rows={2}
              style={{ marginBottom: 8 }}
            />
            <TextArea
              value={aiFindings}
              onChange={(e) => setAiFindings(e.target.value)}
              placeholder="查体/检验结果（选填）"
              rows={2}
              style={{ marginBottom: 8 }}
            />
            <Button type="primary" ghost loading={aiLoading} onClick={onAiDiagnose}>
              AI 推荐诊断
            </Button>

            {aiResult && (
              <div style={{ marginTop: 16 }}>
                <List
                  dataSource={aiResult.top3}
                  renderItem={(item, idx) => (
                    <List.Item
                      actions={[
                        <Button
                          key="adopt"
                          type="link"
                          size="small"
                          onClick={() => adoptDiagnosis(`${item.diagnosis} (${item.icd10})`)}
                        >
                          采纳
                        </Button>,
                      ]}
                    >
                      <Space direction="vertical" style={{ width: '100%' }} size={4}>
                        <Space>
                          <Tag color="blue">TOP{idx + 1}</Tag>
                          <Text strong>{item.diagnosis}</Text>
                          <Text type="secondary">ICD-10: {item.icd10}</Text>
                          <Tag color={item.probability > 0.3 ? 'green' : 'default'}>
                            {(item.probability * 100).toFixed(0)}%
                          </Tag>
                        </Space>
                        <Text type="secondary">依据：{item.evidence.join('；')}</Text>
                      </Space>
                    </List.Item>
                  )}
                />
                <Paragraph type="warning" style={{ marginTop: 8 }}>
                  ⚠ {aiResult.disclaimer}
                </Paragraph>
              </div>
            )}
          </Card>
        </Col>
      </Row>

      {/* 开处方弹窗 */}
      <Modal
        title={`电子处方 · 患者 ${visit?.patientName ?? '-'}`}
        open={rxOpen}
        width={860}
        okText="提交处方（合理用药审核）"
        cancelText="取消"
        confirmLoading={rxSaving}
        onOk={onSubmitPrescription}
        onCancel={() => setRxOpen(false)}
        forceRender
      >
        <Form form={rxForm} layout="vertical" size="small">
          <Form.List
            name="items"
            initialValue={[{ quantity: 1, usage: '口服', frequency: 'tid', days: 3 }]}
          >
            {(fields, { add, remove }) => (
              <>
                {fields.map(({ key, name, ...restField }) => (
                  <Row key={key} gutter={6} align="middle" style={{ marginBottom: 8 }}>
                    <Col span={8}>
                      <Form.Item
                        {...restField}
                        name={[name, 'drugId']}
                        noStyle
                        rules={[{ required: true, message: '选择药品' }]}
                      >
                        <Select
                          showSearch
                          placeholder="选择药品"
                          optionFilterProp="label"
                          onChange={() => runDrugCheck()}
                          options={drugs.map((d) => ({
                            value: d.id,
                            label: `${d.name}（${d.spec ?? '-'}）¥${d.price}`,
                          }))}
                          style={{ width: '100%' }}
                        />
                      </Form.Item>
                    </Col>
                    <Col span={3}>
                      <Form.Item
                        {...restField}
                        name={[name, 'quantity']}
                        noStyle
                        rules={[{ required: true, message: '数量' }]}
                      >
                        <InputNumber min={1} max={99} placeholder="数量" style={{ width: '100%' }} />
                      </Form.Item>
                    </Col>
                    <Col span={3}>
                      <Form.Item {...restField} name={[name, 'usage']} noStyle>
                        <Select
                          onChange={() => runDrugCheck()}
                          options={['口服', '静脉滴注', '肌注', '外用'].map((u) => ({ value: u, label: u }))}
                          style={{ width: '100%' }}
                        />
                      </Form.Item>
                    </Col>
                    <Col span={3}>
                      <Form.Item {...restField} name={[name, 'dailyDoseMg']} noStyle>
                        <InputNumber
                          min={0}
                          step={50}
                          placeholder="日剂量mg"
                          style={{ width: '100%' }}
                          onChange={() => runDrugCheck()}
                        />
                      </Form.Item>
                    </Col>
                    <Col span={2}>
                      <Form.Item {...restField} name={[name, 'frequency']} noStyle>
                        <Select
                          onChange={() => runDrugCheck()}
                          options={['qd', 'bid', 'tid', 'qid', 'prn', 'q8h'].map((f) => ({ value: f, label: f }))}
                          style={{ width: '100%' }}
                        />
                      </Form.Item>
                    </Col>
                    <Col span={2}>
                      <Form.Item {...restField} name={[name, 'days']} noStyle>
                        <InputNumber min={1} max={90} placeholder="天" style={{ width: '100%' }} />
                      </Form.Item>
                    </Col>
                    <Col span={1}>
                      <Button type="link" danger icon={<PlusOutlined rotate={45} />} onClick={() => { remove(name); setTimeout(runDrugCheck, 0); }} />
                    </Col>
                  </Row>
                ))}
                <Button type="dashed" block icon={<PlusOutlined />} onClick={() => { add({ quantity: 1, usage: '口服', frequency: 'tid', days: 3 }); setTimeout(runDrugCheck, 0); }}>
                  添加药品
                </Button>
              </>
            )}
          </Form.List>
        </Form>

        {/* 合理用药即时审核结果 */}
        {drugCheckResult?.hasWarning && (
          <Alert
            style={{ marginTop: 12 }}
            type={drugCheckResult.hasHigh ? 'error' : 'warning'}
            showIcon
            message={
              drugCheckResult.hasHigh
                ? `⚠ 存在 ${drugCheckResult.warnings.filter((w) => w.severity === 'HIGH').length} 条禁忌级风险！`
                : `⚡ ${drugCheckResult.warnings.length} 条风险提示（均为中等/轻微）`
            }
            description={
              <ul style={{ paddingLeft: 16, margin: 0 }}>
                {drugCheckResult.warnings.map((w, i) => (
                  <li key={i} style={{ marginBottom: 4 }}>
                    <Tag
                      color={
                        w.severity === 'HIGH' ? 'red' : w.severity === 'MEDIUM' ? 'orange' : 'gold'
                      }
                    >
                      {w.severity}
                    </Tag>
                    {w.message ?? (
                      <>
                        {w.drugA}
                        {w.drugB ? ` + ${w.drugB}` : ''}：{w.recommendation ?? w.mechanism ?? ''}
                      </>
                    )}
                  </li>
                ))}
              </ul>
            }
          />
        )}
        {drugCheckResult?.hasHigh && (
          <div style={{ marginTop: 8 }}>
            <label style={{ cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={acknowledgedRisk}
                onChange={(e) => setAcknowledgedRisk(e.target.checked)}
                style={{ marginRight: 6 }}
              />
              我已了解上述 HIGH 级风险，确认提交此处方
            </label>
          </div>
        )}
        {rxForm.getFieldValue('items')?.length >= 2 && !drugCheckResult && (
          <div style={{ marginTop: 8, color: '#888', fontSize: 12 }}>
            合理用药审核中...（选择药品或填写日剂量后自动触发）
          </div>
        )}

        {rxResult && (
          <Alert
            style={{ marginTop: 12 }}
            type={(rxResult.reviewNotes ?? '').includes('HIGH') ? 'warning' : 'success'}
            showIcon
            message={`处方 ${rxResult.prescriptionNo} 已开具，总金额 ¥${(rxResult.totalAmount ?? 0).toFixed(2)}`}
            description={
              <div>
                {(() => {
                  try {
                    const arr = JSON.parse(rxResult.reviewNotes ?? '[]');
                    return Array.isArray(arr) && arr.length
                      ? arr.map(String).map((n, i) => <div key={i}>⚠ {n}</div>)
                      : '合理用药审核通过，未发现风险项。';
                  } catch {
                    return '合理用药审核通过。';
                  }
                })()}
                <div style={{ marginTop: 4 }}>
                  <Text type="secondary">处方已自动计费并进入收费/药房流程；患者缴费后药房发药。</Text>
                </div>
              </div>
            }
          />
        )}
      </Modal>

      {/* 开检查/检验弹窗 */}
      <Modal
        title={`检查/检验申请 · 患者 ${visit?.patientName ?? '-'}`}
        open={examOpen}
        width={560}
        okText="提交申请"
        cancelText="取消"
        confirmLoading={examSaving}
        onOk={onSubmitExam}
        onCancel={() => setExamOpen(false)}
        forceRender
      >
        <Form form={examForm} layout="vertical" size="small">
          <Form.Item name="examType" label="类型" initialValue="LIS" rules={[{ required: true }]}>
            <Select
              options={[
                { value: 'LIS', label: '检验（LIS）' },
                { value: 'PACS', label: '影像（PACS/RIS）' },
                { value: 'ECG', label: '心电（ECG）' },
              ]}
              onChange={() => examForm.setFieldValue('itemName', undefined)}
            />
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(p, c) => p.examType !== c.examType}>
            {({ getFieldValue }) => {
              const t = (getFieldValue('examType') ?? 'LIS') as ExamType;
              return (
                <Form.Item
                  name="itemName"
                  label="项目"
                  rules={[{ required: true, message: '请选择项目' }]}
                >
                  <Select
                    showSearch
                    optionFilterProp="label"
                    placeholder="选择检查/检验项目"
                    options={EXAM_ITEMS[t].map((it) => ({
                      value: it.name,
                      label: `${it.name} · ¥${it.fee}`,
                    }))}
                  />
                </Form.Item>
              );
            }}
          </Form.Item>
          <Form.Item name="clinicalNote" label="临床诊断/备注">
            <TextArea rows={2} placeholder="申请目的、临床诊断等" />
          </Form.Item>
        </Form>
        <Paragraph type="secondary" style={{ fontSize: 12 }}>
          提交后申请单自动传送至对应医技工作站；费用自动记入待缴，报告完成后推送回本工作站。
        </Paragraph>
      </Modal>

      {/* AI 心电判读结果弹窗 */}
      <Modal
        title={
          <span>
            <RobotOutlined style={{ marginRight: 8, color: '#722ed1' }} />
            AI 心电判读结果 · 双分支神经网络
          </span>
        }
        open={ecgModalOpen}
        onCancel={() => setEcgModalOpen(false)}
        footer={[
          <Button key="close" onClick={() => setEcgModalOpen(false)}>
            关闭
          </Button>,
          <Button
            key="adopt"
            type="primary"
            onClick={() => {
              if (ecgResult?.prediction) {
                const cls = ecgResult.prediction.predicted_class;
                const mapping: Record<string, string> = {
                  NORM: '大致正常心电图',
                  MI: '心肌梗死（MI）',
                  STTC: 'ST-T 改变（STTC）',
                  CD: '心脏扩大（CD）',
                  HYP: '高血压性心脏病（HYP）',
                };
                form.setFieldsValue({
                  diagnosis: `${mapping[cls] ?? cls}（AI 置信度 ${(ecgResult.prediction.confidence * 100).toFixed(1)}%）`,
                });
                message.success('AI 建议已采纳到诊断栏，请结合临床确认');
              }
              setEcgModalOpen(false);
            }}
          >
            采纳到诊断
          </Button>,
        ]}
        width={560}
      >
        {ecgResult?.prediction && (
          <div>
            {/* 预测类别高亮 */}
            <div style={{ textAlign: 'center', marginBottom: 16, padding: 16, background: '#f6ffed', borderRadius: 8 }}>
              <div style={{ fontSize: 14, color: '#666', marginBottom: 4 }}>AI 预测诊断</div>
              <div style={{ fontSize: 28, fontWeight: 'bold', color: '#52c41a' }}>
                {ecgResult.prediction.predicted_class}
              </div>
              <Tag color="green" style={{ marginTop: 4 }}>
                置信度 {(ecgResult.prediction.confidence * 100).toFixed(2)}%
              </Tag>
            </div>

            {/* 概率分布 */}
            <div style={{ marginBottom: 12 }}>
              <div style={{ fontWeight: 'bold', marginBottom: 8 }}>概率分布</div>
              {ecgResult.prediction.class_names.map((name, i) => {
                const prob = ecgResult.prediction.probabilities[i];
                const isTop = name === ecgResult.prediction.predicted_class;
                return (
                  <div key={i} style={{ display: 'flex', alignItems: 'center', margin: '6px 0' }}>
                    <span style={{ width: 60, fontSize: 13, fontFamily: 'monospace' }}>{name}</span>
                    <div style={{ flex: 1, height: 18, background: '#f0f0f0', borderRadius: 4, overflow: 'hidden', margin: '0 8px' }}>
                      <div
                        style={{
                          width: `${prob * 100}%`,
                          height: '100%',
                          background: isTop ? '#52c41a' : '#1890ff',
                          borderRadius: 4,
                          transition: 'width 0.4s ease',
                        }}
                      />
                    </div>
                    <span style={{ width: 64, textAlign: 'right', fontSize: 13 }}>
                      {(prob * 100).toFixed(2)}%
                    </span>
                  </div>
                );
              })}
            </div>

            {/* 模型信息 */}
            <div style={{ fontSize: 12, color: '#999', borderTop: '1px solid #f0f0f0', paddingTop: 12 }}>
              <div>模型：{ecgResult.model_name}（{ecgResult.model_id}）</div>
              <div>处理耗时：{ecgResult.prediction.processing_time_ms?.toFixed(1)} ms</div>
              <div style={{ marginTop: 4, color: '#fa8c16' }}>
                ⚠ AI 建议仅供参考，需医生结合临床症状、查体及其他检查综合判断
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* AI 病历生成结果弹窗 */}
      <Modal
        title={
          <span>
            <RobotOutlined style={{ marginRight: 8, color: '#722ed1' }} />
            AI 病历草稿 ·{' '}
            {mrResult?.mode === 'llm_deepseek'
              ? 'DeepSeek LLM 推理'
              : mrResult?.mode === 'rule_engine'
                ? '规则引擎（匹配关键词）'
                : '兜底模板'}
          </span>
        }
        open={mrModalOpen}
        onCancel={() => setMrModalOpen(false)}
        width={680}
        footer={[
          <Button key="close" onClick={() => setMrModalOpen(false)}>
            关闭
          </Button>,
          <Button key="regenerate" loading={mrGenerating} onClick={handleGenerateMR}>
            重新生成
          </Button>,
          <Button
            key="apply"
            type="primary"
            danger={mrResult?.urgent}
            onClick={() => {
              const r = mrResult?.result;
              if (!r) return;
              form.setFieldsValue({
                diagnosis: r.diagnosis,
                plan: [r.treatmentPlan, r.examSuggestions, r.healthAdvice, r.referral && r.referral !== '否' ? `转诊建议：${r.referral}` : '']
                  .filter(Boolean)
                  .join('\n\n'),
              });
              // 如果是危急值，弹窗红色警告
              if (mrResult.urgent) {
                message.warning('⚠ AI 识别到危急值，建议立即按转诊建议处理');
              }
              message.success('AI 建议已采纳到病历表单，请核对修改');
              setMrModalOpen(false);
            }}
          >
            ✅ 确认填充到病历
          </Button>,
        ]}
      >
        {mrResult?.result && (
          <div>
            {/* 危急值高亮 */}
            {mrResult.urgent && (
              <Alert
                type="error"
                showIcon
                message="🔴 AI 识别到危急值"
                description="建议立即处理并考虑转诊，以下为 AI 生成的紧急处理建议"
                style={{ marginBottom: 16 }}
              />
            )}

            {/* 匹配的关键词（规则引擎时显示） */}
            {mrResult.matched_keywords && mrResult.matched_keywords.length > 0 && (
              <div style={{ marginBottom: 12, fontSize: 12, color: '#888' }}>
                匹配关键词：{mrResult.matched_keywords.map((k) => <Tag key={k} color="blue" style={{ marginRight: 4 }}>{k}</Tag>)}
              </div>
            )}

            {/* 结构化结果卡片 */}
            <Descriptions column={1} size="small" bordered>
              <Descriptions.Item label="初步诊断（含 ICD-10）">
                <Text strong style={{ fontSize: 16, color: mrResult.urgent ? '#cf1322' : '#262626' }}>
                  {mrResult.result.diagnosis}
                </Text>
              </Descriptions.Item>
              <Descriptions.Item label="治疗建议">
                <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.8 }}>{mrResult.result.treatmentPlan}</div>
              </Descriptions.Item>
              <Descriptions.Item label="检查/检验建议">
                <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.8 }}>{mrResult.result.examSuggestions}</div>
              </Descriptions.Item>
              <Descriptions.Item label="健康建议">
                <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.8 }}>{mrResult.result.healthAdvice}</div>
              </Descriptions.Item>
              <Descriptions.Item label="转诊建议">
                {mrResult.result.referral && mrResult.result.referral !== '否' ? (
                  <Tag color={mrResult.urgent ? 'red' : 'orange'}>{mrResult.result.referral}</Tag>
                ) : (
                  <span style={{ color: '#888' }}>否</span>
                )}
              </Descriptions.Item>
            </Descriptions>

            {/* 元信息 + 免责 */}
            <div style={{ fontSize: 12, color: '#999', borderTop: '1px solid #f0f0f0', paddingTop: 12, marginTop: 12 }}>
              <div>
                处理耗时：{mrResult.processingTimeMs?.toFixed(1)} ms · 模式：{mrResult.mode}
              </div>
              <div style={{ marginTop: 4, color: '#fa8c16' }}>
                ⚠ AI 建议仅供参考，需医生结合临床综合判断。
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* AI 智能助手（LangGraph 多智能体） */}
      <Drawer
        title="AI 智能助手 · 多智能体"
        placement="right"
        width={480}
        open={agentDrawerOpen}
        onClose={() => setAgentDrawerOpen(false)}
      >
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message="基于 LangGraph 的 Supervisor 多智能体"
          description={
            <span>
              支持意图：<Tag color="red">ECG 诊断</Tag>（胸痛/胸闷/心电图）、
              <Tag color="blue">病历生成</Tag>（写病历/主诉）、
              <Tag color="green">随访管理</Tag>（随访/康复/出院）
            </span>
          }
        />
        <Input.TextArea
          value={agentInput}
          onChange={(e) => setAgentInput(e.target.value)}
          placeholder="输入您的需求，例如：写病历，主诉：发热咳嗽3天，现病史：3天前受凉，查体：咽部充血"
          rows={4}
          onPressEnter={(e) => {
            if (!e.shiftKey) {
              e.preventDefault();
              handleAgentChat();
            }
          }}
        />
        <Button
          type="primary"
          block
          style={{ marginTop: 12 }}
          onClick={handleAgentChat}
          loading={agentLoading}
        >
          发送
        </Button>
        {agentIntent && (
          <div style={{ marginTop: 16, fontSize: 12, color: '#888' }}>
            识别意图：
            <Tag color="purple">{agentIntent}</Tag>
          </div>
        )}
        {agentOutput && (
          <div
            style={{
              marginTop: 12,
              whiteSpace: 'pre-wrap',
              background: '#f5f5f5',
              padding: 12,
              borderRadius: 8,
              fontSize: 13,
              lineHeight: 1.6,
            }}
          >
            {agentOutput}
          </div>
        )}
      </Drawer>
    </div>
  );
}
