import { api } from './client';

/**
 * ICU 重症监护 API：生命体征 / APACHE II / SOFA / qSOFA / 脓毒症预警。
 */

export interface PatientVital {
  id: number;
  patientId: number;
  hr?: number;
  sbp?: number;
  dbp?: number;
  map?: number;
  rr?: number;
  temp?: number;
  spo2?: number;
  consciousness?: string;
  gcs?: number;
  urineMl?: number;
  note?: string;
  recordedAt?: string;
  recordedBy?: number;
}

export interface ApacheScore {
  id: number;
  patientId: number;
  apacheIi?: number;
  sofa?: number;
  qsofa?: number;
  gcs?: number;
  sepsisRisk?: 'LOW' | 'MEDIUM' | 'HIGH';
  aps?: number;
  agePoints?: number;
  chronicHealth?: number;
  scoredAt?: string;
}

export const saveVital = (data: Omit<PatientVital, 'id' | 'recordedAt' | 'map'>) =>
  api.post<PatientVital>('/icu/vitals', data);

export const listVitalsByPatient = (patientId: number) =>
  api.get<PatientVital[]>(`/icu/vitals/patient/${patientId}`);

export const latestVital = (patientId: number) =>
  api.get<PatientVital>(`/icu/vitals/patient/${patientId}/latest`);

export const autoScore = (patientId: number) =>
  api.post<ApacheScore>(`/icu/score/patient/${patientId}/auto`);

export const listScoresByPatient = (patientId: number) =>
  api.get<ApacheScore[]>(`/icu/score/patient/${patientId}`);
