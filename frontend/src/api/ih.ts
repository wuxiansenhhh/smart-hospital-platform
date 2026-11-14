import { api } from './client';
import type { ConsultSession, Drug, Prescription, PrescriptionStatus, PrescriptionTemplate } from './types';

// ========== 线上问诊 ==========

/** 创建线上问诊会话 */
export function createSession(data: {
  patientId: number;
  doctorId: number;
  chiefComplaint: string;
  symptoms: string;
}) {
  return api.post<ConsultSession>('/internet-hospital/consult-sessions', data);
}

/** 完成问诊会话 */
export function completeSession(
  id: number,
  data: { diagnosis: string; treatmentPlan: string; prescriptionId?: number | null }
) {
  return api.post<ConsultSession>(`/internet-hospital/consult-sessions/${id}/complete`, data);
}

/** 我的待接诊会话 */
export function listMySessions() {
  return api.get<ConsultSession[]>('/internet-hospital/consult-sessions/mine');
}

/** 全部会话 */
export function listAllSessions() {
  return api.get<ConsultSession[]>('/internet-hospital/consult-sessions');
}

// ========== 处方模板 ==========

export function listTemplates(category?: string, keyword?: string) {
  return api.get<PrescriptionTemplate[]>('/internet-hospital/prescription-templates', {
    ...(category ? { category } : {}),
    ...(keyword ? { keyword } : {}),
  });
}

export function saveTemplate(t: Partial<PrescriptionTemplate>) {
  return api.post<PrescriptionTemplate>('/internet-hospital/prescription-templates', t);
}

export function applyTemplate(templateId: number, prescriptionId: number) {
  return api.post<string>(
    `/internet-hospital/prescription-templates/${templateId}/apply/${prescriptionId}`
  );
}

// ========== 电子处方流转 ==========

export function submitPrescription(id: number) {
  return api.post<Prescription>(`/internet-hospital/prescriptions/${id}/submit`);
}

export function markPaid(id: number) {
  return api.post<Prescription>(`/internet-hospital/prescriptions/${id}/paid`);
}

export function reviewPrescription(id: number, data: { reviewer: string; notes: string }) {
  return api.post<Prescription>(`/internet-hospital/prescriptions/${id}/review`, data);
}

export function startDispensing(id: number) {
  return api.post<Prescription>(`/internet-hospital/prescriptions/${id}/start-dispensing`);
}

export function dispensePrescription(id: number) {
  return api.post<Prescription>(`/internet-hospital/prescriptions/${id}/dispense`);
}

export function flowPrescriptions(stage?: string) {
  return api.get<Prescription[]>('/internet-hospital/prescriptions/flow', {
    ...(stage ? { stage } : {}),
  });
}

// ========== AI 辅助开方 ==========

export function recommendDrugs(diagnosis: string) {
  return api.get<Drug[]>('/internet-hospital/ai/recommend', { diagnosis });
}

export type { PrescriptionStatus };
