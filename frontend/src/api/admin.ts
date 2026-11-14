import { api } from './client';
import type { Department, Doctor, Role, ScheduleVO, UserVO } from './types';

/**
 * 系统管理 API（ADMIN）：用户 / 科室 / 医生 / 排班。
 */

// ---------- 用户 ----------

export const listUsers = () => api.get<UserVO[]>('/admin/users');

export interface CreateUserInput {
  username: string;
  name?: string;
  role: Role;
  doctorId?: number | null;
  password?: string;
}

export const createUser = (data: CreateUserInput) => api.post<UserVO>('/admin/users', data);

export const toggleUser = (id: number) => api.post<UserVO>(`/admin/users/${id}/toggle`);

export const resetPassword = (id: number) =>
  api.post<null>(`/admin/users/${id}/reset-password`);

// ---------- 科室 ----------

export const listAllDepartments = () => api.get<Department[]>('/admin/departments');

export interface CreateDepartmentInput {
  code: string;
  name?: string;
  category?: string;
  location?: string;
  intro?: string;
}

export const createDepartment = (data: CreateDepartmentInput) =>
  api.post<Department>('/admin/departments', data);

export const toggleDepartment = (id: number) => api.post<Department>(`/admin/departments/${id}/toggle`);

// ---------- 医生 ----------

export const listAllDoctors = () => api.get<Doctor[]>('/admin/doctors');

export interface CreateDoctorInput {
  deptId: number;
  name: string;
  title?: string;
  gender?: number;
  intro?: string;
}

export const createDoctor = (data: CreateDoctorInput) => api.post<Doctor>('/admin/doctors', data);

// ---------- 排班 ----------

export const listSchedulesByDate = (date?: string) =>
  api.get<ScheduleVO[]>('/admin/schedules', date ? { date } : undefined);

export interface GenerateScheduleInput {
  doctorId: number;
  days?: number;
  quota?: number;
  fee?: number;
}

export const generateSchedules = (data: GenerateScheduleInput) =>
  api.post<number>('/admin/schedules/generate', data);
