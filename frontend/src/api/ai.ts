import axios from 'axios';
import { api } from './client';

/** AI 智能诊断辅助响应 */
export interface AiDiagnosis {
  requestId: string;
  top3: {
    diagnosis: string;
    icd10: string;
    probability: number;
    evidence: string[];
  }[];
  disclaimer: string;
}

/** AI 病历质控响应 */
export interface AiEmrIssue {
  type: 'COMPLETENESS' | 'TERMINOLOGY' | 'LOGIC';
  severity: 'LOW' | 'MEDIUM' | 'HIGH';
  field: string;
  message: string;
  suggestion?: string;
}
export interface AiEmrQc {
  requestId: string;
  issues: AiEmrIssue[];
  score: number;
}

/** AI 风险预警响应 */
export interface AiRisk {
  requestId: string;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
  score: number;
  recommendations: string[];
}

/** AI 心电判读响应 */
export interface AiEcg {
  requestId: string;
  rhythm: string;
  heartRate: number;
  diagnosis: string;
  confidence: number;
  findings: string[];
  disclaimer: string;
}

/** AI 智能导诊响应 */
export interface AiGuide {
  requestId: string;
  top3: {
    deptName: string;
    score: number;
    reason: string;
  }[];
  disclaimer: string;
}

const instance = axios.create({ baseURL: '/ai', timeout: 15000 });
instance.interceptors.response.use(
  (res) => res.data,
  (err) => Promise.reject(err),
);

export const aiDiagnosis = (data: { chiefComplaint: string; examFindings?: string }) =>
  instance.post<AiDiagnosis, AiDiagnosis>('/diagnosis', data);

export const aiEmrQc = (data: { emrText: string; recordType?: string }) =>
  instance.post<AiEmrQc, AiEmrQc>('/emr-qc', data);

export const aiRiskWarning = (data: { patientId: number; context?: Record<string, unknown> }) =>
  instance.post<AiRisk, AiRisk>('/risk-warning', data);

export const aiEcg = (data: { patientId?: number; heartRate?: number; waveformHint?: string }) =>
  instance.post<AiEcg, AiEcg>('/ecg', data);

export const aiGuide = (data: { symptom: string }) =>
  instance.post<AiGuide, AiGuide>('/guide', data);

/** —— 以下为 FastAPI 模型推理接口（通过 Spring Boot AIController 转发） —— */

/** ECG 双分支神经网络预测结果（来自 FastAPI /api/models/ecg/predict） */
export interface EcgPredictResult {
  predicted_class: string;
  confidence: number;
  probabilities: number[];
  class_names: string[];
  processing_time_ms: number;
}

/** ECG 预测响应（Spring Boot AIController 包装） */
export interface EcgPredictResponse {
  status: 'success' | 'error';
  model_id: string;
  model_name: string;
  prediction: EcgPredictResult;
  probabilities?: number[];
  class_names?: string[];
  confidence?: number;
  processing_time_ms: number;
  timestamp?: string;
  message?: string;
}

/**
 * AI 心电判读：传 ECG .npy 文件路径，后端转发到 FastAPI 双分支神经网络
 * @param filePath 绝对路径，如 "D:/xxx/signals_npy/1.npy"
 */
export const aiEcgPredict = (filePath: string) =>
  api.post<EcgPredictResponse>('/ai/ecg', { filePath });

/** 检查 AI 服务健康状态 */
export const aiHealthCheck = () =>
  api.get<{ status: string; models_loaded?: number; message?: string }>('/ai/health');

/** —— AI 病历生成（规则引擎 / LLM 双模式） —— */

export interface MedicalRecordGenerated {
  diagnosis: string;
  treatmentPlan: string;
  examSuggestions: string;
  healthAdvice: string;
  referral: string;
}

export interface MedicalRecordGenerateResponse {
  status: 'success' | 'error';
  mode?: 'rule_engine' | 'llm_deepseek' | 'fallback';
  result?: MedicalRecordGenerated;
  matched_keywords?: string[];
  urgent?: boolean;
  processingTimeMs?: number;
  disclaimer?: string;
  message?: string;
}

/**
 * AI 生成病历草稿
 * @param payload 主诉/现病史/查体等
 */
export const aiGenerateMedicalRecord = (payload: {
  patientName?: string;
  age?: string;
  gender?: string;
  chiefComplaint: string;
  presentIllness?: string;
  physicalExam?: string;
}) => api.post<MedicalRecordGenerateResponse>('/ai/medical-record/generate', payload);

/** —— 临床辅助决策多智能体（LangGraph Supervisor） —— */

export interface AgentChatResponse {
  success: boolean;
  intent?: string;
  output?: string;
  messages?: { role: string; content: string }[];
  error?: string;
}

/** 多智能体对话：由 Supervisor 动态调度 ECG/病历/随访 Agent */
export const agentChat = (input: string, threadId = 'default') =>
  api.post<AgentChatResponse>('/ai/agent/chat', { input, thread_id: threadId });

/** 多智能体服务健康检查 */
export const agentHealth = () =>
  api.get<{ status: string; agents?: string[] }>('/ai/agent/health');
