import { api } from './client';
import type { MedicalRecord, Visit } from './types';

/**
 * 就诊 + 电子病历 API（Phase 2）。
 */

/** 接诊：由预约创建就诊记录 */
export const startVisit = (appointmentId: number) =>
  api.post<Visit>('/visits/start', { appointmentId });

/** 结束就诊 */
export const completeVisit = (visitId: number) =>
  api.post<Visit>(`/visits/${visitId}/complete`);

/** 患者就诊记录列表 */
export const listVisitsByPatient = (patientId: number) =>
  api.get<Visit[]>(`/visits/patient/${patientId}`);

/** 保存病历（后端联动 AI 质控），返回含 aiIssues / aiQcScore 的病历 VO */
export const saveEmr = (data: {
  visitId: number;
  chiefComplaint: string;
  presentIllness?: string;
  pastHistory?: string;
  physicalExam?: string;
  diagnosis: string;
  plan?: string;
}) => api.post<MedicalRecord>('/emr/records', data);

/** 患者病历列表 */
export const listEmrByPatient = (patientId: number) =>
  api.get<MedicalRecord[]>(`/emr/records/patient/${patientId}`);

/** 某次就诊的病历 */
export const listEmrByVisit = (visitId: number) =>
  api.get<MedicalRecord[]>(`/emr/records/visit/${visitId}`);

/**
 * EMR 模板 API
 */
export interface EmrTemplateField {
  key: string;
  label: string;
  type: string;
  required?: boolean;
  options?: string[];
}
export interface EmrTemplate {
  id: number;
  code: string;
  name: string;
  category: string;
  scope: string;
  structure?: string | null;
  contentTemplate?: string | null;
}

export const listEmrTemplates = (deptId?: number | null, doctorId?: number | null) => {
  const params: any = {};
  if (deptId != null) params.deptId = deptId;
  if (doctorId != null) params.doctorId = doctorId;
  return api.get<EmrTemplate[]>('/emr-template/list', params);
};

export const renderEmrTemplate = (id: number, values: Record<string, string>) =>
  api.post<string>(`/emr-template/${id}/render`, { values });

export const aiDraft = (chiefComplaint: string, diagnosis: string) =>
  api.post<string>('/emr-template/ai-draft', { chiefComplaint, diagnosis });
