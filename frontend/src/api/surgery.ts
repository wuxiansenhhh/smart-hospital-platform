import { api } from './client';
import type {
  AnesthesiaRecord,
  AnesthesiaType,
  AsaStatus,
  OperatingRoom,
  RoomStatus,
  Surgery,
  SurgeryApply,
  WoundClass,
} from './types';

/**
 * 手术麻醉管理 API（Phase 6）：手术申请/术前评估/排程/术中/术后/手术室/麻醉记录。
 */

// ---------- 手术申请 ----------

export const applySurgery = (data: {
  patientId: number;
  deptId: number;
  preOpDiagnosis: string;
  proposedProcedure: string;
  surgerySite?: string;
  patientPosition?: string;
  urgency?: number;
  expectedDate?: string;
  proposedAnesthesia?: string;
  note?: string;
}) => api.post<SurgeryApply>('/surgery/apply', data);

export const preOpAssess = (data: {
  applyId: number;
  anesthesiologistId: number;
  asaStatus: AsaStatus;
  anesthesiologistName?: string;
  pastHistory?: string;
  allergy?: string;
  airway?: string;
  labSummary?: string;
  anesthesiaPlan?: string;
}) => api.post<SurgeryApply>('/surgery/preop-assess', data);

export const cancelApply = (id: number, reason?: string) =>
  api.post<SurgeryApply>(
    reason
      ? `/surgery/apply/${id}/cancel?reason=${encodeURIComponent(reason)}`
      : `/surgery/apply/${id}/cancel`,
  );

// ---------- 排程与术中 ----------

export const scheduleSurgery = (data: {
  applyId: number;
  roomId: number;
  surgeonId: number;
  surgeonName?: string;
  assistantId?: number;
  assistantName?: string;
  anesthesiologistId?: number;
  anesthesiologistName?: string;
  scrubNurseId?: number;
  scrubNurseName?: string;
  circulatingNurseId?: number;
  circulatingNurseName?: string;
  scheduledStart?: string;
  anesthesiaType?: AnesthesiaType;
}) => api.post<Surgery>('/surgery/schedule', data);

export const startSurgery = (id: number) => api.post<Surgery>(`/surgery/${id}/start`);

export const saveSurgeryRecord = (data: {
  surgeryId: number;
  procedureName?: string;
  postOpDiagnosis?: string;
  procedureDetail?: string;
  findings?: string;
  bloodLoss?: number;
  bloodTransfusion?: number;
  urineOutput?: number;
  specimen?: string;
  woundClass?: WoundClass;
}) => api.post<Surgery>('/surgery/record', data);

export const completeSurgery = (id: number) => api.post<Surgery>(`/surgery/${id}/complete`);

export const dischargePacu = (id: number) => api.post<Surgery>(`/surgery/${id}/discharge-pacu`);

// ---------- 查询 ----------

export const listApplies = () => api.get<SurgeryApply[]>('/surgery/applies');

export const listSurgeries = () => api.get<Surgery[]>('/surgery/list');

export const listSurgeriesByStatus = (status: string) =>
  api.get<Surgery[]>(`/surgery/status/${status}`);

export const listSurgeriesByPatient = (patientId: number) =>
  api.get<Surgery[]>(`/surgery/patient/${patientId}`);

export const getSurgery = (id: number) => api.get<Surgery>(`/surgery/${id}`);

// ---------- 手术室 ----------

export const listRooms = () => api.get<OperatingRoom[]>('/surgery/rooms');

export const updateRoomStatus = (id: number, status: RoomStatus) =>
  api.post<OperatingRoom>(`/surgery/rooms/${id}/status?status=${status}`);

// ---------- 麻醉记录 ----------

export const saveAnesthesiaRecord = (data: {
  surgeryId: number;
  anesthesiologistId?: number;
  anesthesiologistName?: string;
  induction?: string;
  maintenance?: string;
  medication?: string;
  events?: string;
  vitalSigns?: string;
  infusionVolume?: number;
  complication?: string;
  postOpAssessment?: string;
}) => api.post<AnesthesiaRecord>('/anesthesia/record', data);

export const startAnesthesia = (surgeryId: number) =>
  api.post<AnesthesiaRecord>(`/anesthesia/surgery/${surgeryId}/start`);

export const finishAnesthesia = (surgeryId: number) =>
  api.post<AnesthesiaRecord>(`/anesthesia/surgery/${surgeryId}/finish`);

export const getAnesthesiaBySurgery = (surgeryId: number) =>
  api.get<AnesthesiaRecord | null>(`/anesthesia/surgery/${surgeryId}`);

export const listAnesthesiaByPatient = (patientId: number) =>
  api.get<AnesthesiaRecord[]>(`/anesthesia/patient/${patientId}`);

// ---------- 三方安全核查 ----------

export type SafetyRole = 'SURGEON' | 'ANESTHESIOLOGIST' | 'NURSE';

export const safetyCheck = (surgeryId: number, role: SafetyRole) =>
  api.post<Surgery>(`/surgery/${surgeryId}/safety-check`, { role });

export const undoSafetyCheck = (surgeryId: number, role: SafetyRole) =>
  api.post<Surgery>(`/surgery/${surgeryId}/safety-check/undo`, { role });
