import { api } from './client';
import type { Appointment, Department, Doctor, Patient, Schedule } from './types';

/** 科室列表 */
export const getDepartments = () => api.get<Department[]>('/departments');

/** 按科室查询医生 */
export const getDoctors = (deptId: number) =>
  api.get<Doctor[]>('/doctors', { deptId });

/** 按医生查询号源 */
export const getSchedules = (
  doctorId: number,
  fromDate?: string,
  toDate?: string,
) => api.get<Schedule[]>('/schedules', { doctorId, fromDate, toDate });

/** 患者建档（身份证号幂等） */
export const createPatient = (data: {
  name: string;
  gender: number;
  idCard: string;
  phone: string;
  address?: string;
}) => api.post<Patient>('/patients', data);

/** 查询患者 */
export const getPatient = (id: number) => api.get<Patient>(`/patients/${id}`);

/** 创建预约（挂号） */
export const createAppointment = (data: { patientId: number; scheduleId: number }) =>
  api.post<Appointment>('/appointments', data);

/** 查询预约 */
export const getAppointment = (id: number) =>
  api.get<Appointment>(`/appointments/${id}`);

/** 患者的预约列表 */
export const getAppointments = (patientId: number) =>
  api.get<Appointment[]>('/appointments', { patientId });

/** 取消预约 */
export const cancelAppointment = (id: number) =>
  api.post<{ success: boolean }>(`/appointments/${id}/cancel`);
