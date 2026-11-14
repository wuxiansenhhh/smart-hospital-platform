import { api } from './client';
import type {
  ChannelRescue,
  EmergencyObservation,
  EmergencyRescue,
  EmergencyTriage,
  EmergencyVisit,
  ObservationStatus,
  VisitOutcome,
} from './types';

/**
 * 急诊管理 API（Phase 5）：分诊 / 就诊 / 抢救 / 留观。
 */

// ---------- 分诊 ----------

/** 急诊分诊（后端自动计算级别与绿色通道） */
export const triage = (data: {
  patientId: number;
  chiefComplaint: string;
  temperature?: number;
  pulse?: number;
  respiration?: number;
  systolic?: number;
  diastolic?: number;
  spo2?: number;
  consciousness?: string;
}) => api.post<EmergencyTriage>('/emergency/triage', data);

export const listTriage = () => api.get<EmergencyTriage[]>('/emergency/triage');
export const getTriage = (id: number) => api.get<EmergencyTriage>(`/emergency/triage/${id}`);

// ---------- 急诊就诊 ----------

export const listActiveVisits = () => api.get<EmergencyVisit[]>('/emergency/active');
export const listTodayVisits = () => api.get<EmergencyVisit[]>('/emergency/today');
export const getVisit = (id: number) => api.get<EmergencyVisit>(`/emergency/visit/${id}`);

/** 医生接诊 */
export const receiveVisit = (id: number) =>
  api.post<EmergencyVisit>(`/emergency/visit/${id}/receive`);

/** 保存急诊病历 */
export const saveEmergencyEmr = (data: {
  visitId: number;
  chiefComplaint?: string;
  presentIllness?: string;
  pastHistory?: string;
  physicalExam?: string;
  diagnosis?: string;
  treatmentPlan?: string;
}) => api.post<EmergencyVisit>('/emergency/visit/emr', data);

/** 结束就诊（填写转归） */
export const completeVisit = (data: {
  visitId: number;
  diagnosis?: string;
  treatmentPlan?: string;
  outcome: VisitOutcome;
}) => api.post<EmergencyVisit>('/emergency/visit/complete', data);

// ---------- 抢救 ----------

export const startRescue = (data: {
  visitId: number;
  leadDoctor?: string;
  anesthesiologist?: string;
  nurses?: string;
  rescueDiagnosis?: string;
  rescueProcess?: string;
  medications?: string;
  outcome?: string;
}) => api.post<EmergencyRescue>('/emergency/rescue', data);

export const completeRescue = (id: number, data: {
  leadDoctor?: string;
  anesthesiologist?: string;
  nurses?: string;
  rescueDiagnosis?: string;
  rescueProcess?: string;
  medications?: string;
  outcome?: string;
}) => api.post<EmergencyRescue>(`/emergency/rescue/${id}/complete`, data);

export const listOngoingRescues = () =>
  api.get<EmergencyRescue[]>('/emergency/rescue/ongoing');

export const listRescuesByVisit = (visitId: number) =>
  api.get<EmergencyRescue[]>(`/emergency/rescue/visit/${visitId}`);

// ---------- 留观 ----------

export const admitObservation = (data: {
  visitId: number;
  bedNo?: string;
  obsDiagnosis?: string;
  obsProgress?: string;
}) => api.post<EmergencyObservation>('/emergency/observation', data);

export const updateObservationProgress = (id: number, progress: string) =>
  api.post<EmergencyObservation>(`/emergency/observation/${id}/progress?progress=${encodeURIComponent(progress)}`);

export const dischargeObservation = (
  id: number,
  destination: ObservationStatus,
  note?: string,
) => api.post<EmergencyObservation>(
    `/emergency/observation/${id}/discharge?destination=${destination}${note ? `&note=${encodeURIComponent(note)}` : ''}`,
  );

export const listOngoingObservations = () =>
  api.get<EmergencyObservation[]>('/emergency/observation/ongoing');

export const listObservationsByVisit = (visitId: number) =>
  api.get<EmergencyObservation[]>(`/emergency/observation/visit/${visitId}`);

// ---------- 绿色通道 ----------

/** 绿色通道抢救监控列表 */
export const listChannelRescues = () =>
  api.get<ChannelRescue[]>('/emergency/green-channel/all');

/** 激活绿色通道（胸痛/卒中/创伤） */
export const activateChannel = (rescueId: number, channel: string) =>
  api.post<EmergencyRescue>(`/emergency/rescue/${rescueId}/activate-channel?channel=${channel}`);

/** 记录绿色通道时间节点（node: ecg / troponin / thrombolysis / cath_lab / ct / rtpa / thrombectomy） */
export const recordChannelNode = (rescueId: number, node: string, when?: string) =>
  api.post<EmergencyRescue>(`/emergency/rescue/${rescueId}/node?node=${node}${when ? `&when=${encodeURIComponent(when)}` : ''}`);

// ---------- 急诊转住院 ----------

/** 急诊一键转住院 */
export const transferToInpatient = (data: {
  visitId: number;
  deptId: number;
  doctorId: number;
  bedId?: number;
}) => api.post<{
  admissionNo: string;
  admissionId: number;
  patientName: string;
  deptName: string;
  bedNo: string;
}>(
  '/emergency/transfer-to-inpatient',
  data,
);
