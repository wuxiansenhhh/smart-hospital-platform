// 医院统一事件中心 API
import { api } from './client';

export type EventSeverity = 'info' | 'warning' | 'critical';

export interface HospitalEvent {
  id: number;
  eventNo: string;
  eventType: string;
  entityType?: string;
  entityId?: string;
  patientId?: number;
  departmentId?: number;
  buildingId?: string;
  floor?: number;
  location?: string;
  severity: EventSeverity;
  source?: string;
  timestamp: string;
  summary: string;
  payload?: string;
}

export const listEvents = () => api.get<HospitalEvent[]>('/hospital/events');
export const listPatientEvents = (patientId: number) =>
  api.get<HospitalEvent[]>(`/hospital/events/patient/${patientId}`);
