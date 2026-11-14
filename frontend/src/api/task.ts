// 医院统一任务中心 API
import { api } from './client';

export type TaskStatus = 'PENDING' | 'ASSIGNED' | 'PROCESSING' | 'COMPLETED' | 'CLOSED';

export interface HospitalTask {
  id: number;
  taskNo: string;
  type: string;
  title: string;
  description?: string;
  priority: 'P1' | 'P2' | 'P3' | 'P4';
  status: TaskStatus;
  sourceAlertNo?: string;
  buildingId?: string;
  floor?: number;
  location?: string;
  targetEntityId?: string;
  assignee?: string;
  createdBy?: string;
  createdAt: string;
  assignedAt?: string;
  startedAt?: string;
  completedAt?: string;
  closedAt?: string;
  closeReason?: string;
}

export const listTasks = () => api.get<HospitalTask[]>('/hospital/tasks');
export const countOpenTasks = () => api.get<{ pending: number }>('/hospital/tasks/count');
export const assignTask = (id: number, assignee: string) =>
  api.post<HospitalTask>(`/hospital/tasks/${id}/assign`, { assignee });
export const startTask = (id: number) => api.post<HospitalTask>(`/hospital/tasks/${id}/start`);
export const completeTask = (id: number, note?: string) =>
  api.post<HospitalTask>(`/hospital/tasks/${id}/complete`, { note });
export const closeTask = (id: number, reason?: string) =>
  api.post<HospitalTask>(`/hospital/tasks/${id}/close`, { reason });
