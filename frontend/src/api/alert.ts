// 医院统一告警中心 API
import { api } from './client';

export type AlertLevel = 'CRITICAL' | 'MAJOR' | 'MINOR';
export type AlertStatus = 'PENDING' | 'PROCESSING' | 'RESOLVED' | 'CLOSED';

export interface HospitalAlert {
  id: number;
  alertNo: string;
  type: string;
  level: AlertLevel;
  message: string;
  buildingId?: string;
  floor?: number;
  location?: string;
  targetRoomId?: string;
  targetEntityId?: string;
  status: AlertStatus;
  handler?: string;
  handleNote?: string;
  createdAt: string;
  handledAt?: string;
  resolvedAt?: string;
}

export const listAlerts = () => api.get<HospitalAlert[]>('/hospital/alerts');
export const countPendingAlerts = () =>
  api.get<{ pending: number }>('/hospital/alerts/count');
export const acknowledgeAlert = (id: number, handler?: string) =>
  api.post<HospitalAlert>(`/hospital/alerts/${id}/acknowledge`, { handler });
export const resolveAlert = (id: number, note?: string) =>
  api.post<HospitalAlert>(`/hospital/alerts/${id}/resolve`, { note });
export const closeAlert = (id: number) =>
  api.post<HospitalAlert>(`/hospital/alerts/${id}/close`);
