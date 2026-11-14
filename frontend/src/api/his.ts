import { api } from './client';
import type {
  ChargeItem,
  DashboardStats,
  Drug,
  ExamRequest,
  ExamType,
  Patient,
  PayChannel,
  Payment,
  Prescription,
  PrescriptionItem,
} from './types';

/**
 * HIS 业务 API（Phase 3）：药品 / 处方 / 检查检验 / 收费 / 驾驶舱 / 患者搜索。
 */

// ---------- 药品 ----------

export const listDrugs = (keyword?: string) =>
  api.get<Drug[]>('/drugs', keyword ? { keyword } : undefined);

// ---------- 处方 ----------

export interface PrescriptionCreateData {
  visitId: number;
  items: {
    drugId: number;
    quantity: number;
    usage: string;
    dosage?: string;
    frequency?: string;
    days?: number;
  }[];
}

/** 开具处方（后端自动做合理用药审核并计费） */
export const createPrescription = (data: PrescriptionCreateData) =>
  api.post<Prescription>('/prescriptions', data);

/** 待发药处方列表（药房） */
export const listPendingPrescriptions = () =>
  api.get<Prescription[]>('/prescriptions/pending');

/** 患者的处方列表 */
export const listPrescriptionsByPatient = (patientId: number) =>
  api.get<Prescription[]>('/prescriptions', { patientId });

/** 处方详情（含明细） */
export const getPrescription = (id: number) =>
  api.get<Prescription>(`/prescriptions/${id}`);

/** 发药 */
export const dispensePrescription = (id: number) =>
  api.post<Prescription>(`/prescriptions/${id}/dispense`);

/** 取消处方（退库存） */
export const cancelPrescription = (id: number) =>
  api.post<Prescription>(`/prescriptions/${id}/cancel`);

// ---------- 检查 / 检验 ----------

export const createExam = (data: {
  visitId: number;
  examType: ExamType;
  itemName: string;
  clinicalNote?: string;
  fee?: number;
}) => api.post<ExamRequest>('/exams', data);

/** 待执行申请列表（医技），type: LIS | PACS | ECG */
export const listPendingExams = (type?: ExamType) =>
  api.get<ExamRequest[]>('/exams/pending', type ? { type } : undefined);

/** 提交报告 */
export const submitExamReport = (
  id: number,
  data: { reportText: string; reportConclusion: string },
) => api.post<ExamRequest>(`/exams/${id}/report`, data);

/** 患者检查记录 */
export const listExamsByPatient = (patientId: number) =>
  api.get<ExamRequest[]>(`/exams/patient/${patientId}`);

/** 某次就诊的检查 */
export const listExamsByVisit = (visitId: number) =>
  api.get<ExamRequest[]>(`/exams/visit/${visitId}`);

// ---------- 收费 ----------

/** 患者待缴费用 */
export const listUnpaidCharges = (patientId: number) =>
  api.get<ChargeItem[]>('/billing/unpaid', { patientId });

/** 收费结清（返回发票） */
export const payCharges = (patientId: number, channel: PayChannel) =>
  api.post<Payment>('/billing/pay', { patientId, channel });

/** 收费日报 */
export const getDailyReport = (date?: string) =>
  api.get<Record<string, unknown>>('/billing/daily', date ? { date } : undefined);

// ---------- 驾驶舱 ----------

export const getDashboardStats = () => api.get<DashboardStats>('/dashboard/stats');

// ---------- 患者 ----------

export const searchPatients = (keyword?: string) =>
  api.get<Patient[]>('/patients/search', keyword ? { keyword } : undefined);

/** 处方明细类型复用导出 */
export type { PrescriptionItem };
