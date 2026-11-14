import { api } from './client';
import type {
  Bed,
  InpatientAdmission,
  InpatientOrder,
  NursingRecord,
  OrderCategory,
  OrderType,
} from './types';

/**
 * 住院管理 API（Phase 4）：入院/床位/医嘱/护理记录。
 */

// ---------- 入院与床位 ----------

/** 入院登记 */
export const admit = (data: {
  patientId: number;
  deptId: number;
  doctorId: number;
  bedId: number;
  admissionDiagnosis: string;
  deposit?: number;
}) => api.post<InpatientAdmission>('/inpatient/admit', data);

/** 转床 */
export const transferBed = (admissionId: number, bedId: number) =>
  api.post<InpatientAdmission>(`/inpatient/${admissionId}/transfer?bedId=${bedId}`);

/** 出院办理 */
export const discharge = (admissionId: number, data: {
  dischargeDiagnosis: string;
  dischargeSummary?: string;
}) => api.post<InpatientAdmission>(`/inpatient/${admissionId}/discharge`, data);

/** 在院患者列表 */
export const listInHospital = () =>
  api.get<InpatientAdmission[]>('/inpatient/in-hospital');

/** 患者住院记录 */
export const listAdmissionsByPatient = (patientId: number) =>
  api.get<InpatientAdmission[]>(`/inpatient/patient/${patientId}`);

/** 全院床位一览 */
export const listBeds = () => api.get<Bed[]>('/beds');

// ---------- 住院医嘱 ----------

export const createOrder = (data: {
  admissionId: number;
  patientId: number;
  orderType: OrderType;
  category: OrderCategory;
  content: string;
  usage?: string;
  dosage?: string;
  frequency?: string;
  days?: number;
}) => api.post<InpatientOrder>('/orders', data);

export const stopOrder = (id: number, reason?: string) =>
  api.post<InpatientOrder>(`/orders/${id}/stop`, reason ? { reason } : undefined);

export const cancelOrder = (id: number, reason?: string) =>
  api.post<InpatientOrder>(`/orders/${id}/cancel`, reason ? { reason } : undefined);

export const listOrdersByAdmission = (admissionId: number) =>
  api.get<InpatientOrder[]>(`/orders/admission/${admissionId}`);

export const listOrdersByPatient = (patientId: number) =>
  api.get<InpatientOrder[]>(`/orders/patient/${patientId}`);

/** 执行中的医嘱（护士站，状态 ACTIVE） */
export const listActiveOrders = () =>
  api.get<InpatientOrder[]>('/orders/active');

/** 已校对待执行医嘱（护士站，状态 CHECKED） */
export const listCheckedOrders = () =>
  api.get<InpatientOrder[]>('/orders/checked');

/** 已执行医嘱（护士站，状态 EXECUTED） */
export const listExecutedOrders = () =>
  api.get<InpatientOrder[]>('/orders/executed');

/** 历史医嘱（已停止 / 已作废 / 草稿） */
export const listHistoryOrders = () =>
  api.get<InpatientOrder[]>('/orders/history');

/** 医嘱校对：ACTIVE → CHECKED */
export const checkOrder = (id: number) =>
  api.post<InpatientOrder>(`/orders/${id}/check`);

/** 医嘱执行：CHECKED → EXECUTED */
export const executeOrder = (id: number, executedQuantity?: number) =>
  api.post<InpatientOrder>(`/orders/${id}/execute`, { executedQuantity });

/** 撤销校对：CHECKED → ACTIVE */
export const undoCheckOrder = (id: number) =>
  api.post<InpatientOrder>(`/orders/${id}/undo-check`);

/** 撤销执行：EXECUTED → CHECKED */
export const undoExecuteOrder = (id: number) =>
  api.post<InpatientOrder>(`/orders/${id}/undo-execute`);

// ---------- 护理记录 ----------

export const createNursingRecord = (data: {
  admissionId: number;
  patientId: number;
  temperature?: number;
  pulse?: number;
  respiration?: number;
  systolic?: number;
  diastolic?: number;
  spo2?: number;
  painScore?: number;
  consciousness?: string;
  nursingMeasures?: string;
  notes?: string;
}) => api.post<NursingRecord>('/nursing', data);

export const listNursingByAdmission = (admissionId: number) =>
  api.get<NursingRecord[]>(`/nursing/admission/${admissionId}`);

export const listNursingByPatient = (patientId: number) =>
  api.get<NursingRecord[]>(`/nursing/patient/${patientId}`);
