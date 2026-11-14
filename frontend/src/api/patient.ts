import { api } from './client';
import type { Appointment, ChargeItem, ExamRequest, Patient, Prescription } from './types';

// ========== 患者移动端 ==========

export function getMyInfo() {
  return api.get<Patient>('/patient-portal/me');
}

export function getMyAppointments() {
  return api.get<Appointment[]>('/patient-portal/appointments');
}

export function getMyReports() {
  return api.get<ExamRequest[]>('/patient-portal/reports');
}

export function getMyPrescriptions() {
  return api.get<Prescription[]>('/patient-portal/prescriptions');
}

export function getMyBills() {
  return api.get<ChargeItem[]>('/patient-portal/bills');
}
