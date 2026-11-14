import { api } from './client';
import type {
  ExamRequest,
  LabCriticalConfig,
  LabResult,
  LabSpecimen,
  QcData,
} from './types';

// ========== 标本管理 ==========

export function collectSpecimen(params: {
  requestId: number;
  specimenType: string;
  collectionPerson?: string;
}) {
  return api.post<LabSpecimen>('/lab/specimen', params);
}

export function listSpecimens(status?: string) {
  return api.get<LabSpecimen[]>('/lab/specimen', status ? { status } : undefined);
}

export function receiveSpecimen(id: number, person?: string) {
  return api.put<LabSpecimen>(`/lab/specimen/${id}/receive`, undefined, person ? { person } : undefined);
}

export function rejectSpecimen(id: number, reason: string) {
  return api.put<LabSpecimen>(`/lab/specimen/${id}/reject`, undefined, { reason });
}

// ========== 检验结果 ==========

/** 模拟仪器生成结果（根据申请单 itemName 推断项目） */
export function generateResults(requestId: number) {
  return api.post<LabResult[]>(`/lab/result/generate?requestId=${requestId}`);
}

export function listResultsByRequest(requestId: number) {
  return api.get<LabResult[]>(`/lab/result/request/${requestId}`);
}

export function reviewResult(id: number) {
  return api.put<LabResult>(`/lab/result/${id}/review`);
}

export function releaseRequestResults(requestId: number) {
  return api.put<ExamRequest>(`/lab/result/release/${requestId}`);
}

// ========== 危急值 ==========

export function checkCritical(requestId: number) {
  return api.get<LabResult[]>(`/lab/result/check-critical/${requestId}`);
}

export function listUnsentCritical() {
  return api.get<LabResult[]>('/lab/result/critical');
}

export function notifyCritical(id: number) {
  return api.post<{ testItem: string; value: string; patientName: string }>(
    `/lab/result/critical/${id}/notify`);
}

// ========== 危急值配置 ==========

export function listCriticalConfigs() {
  return api.get<LabCriticalConfig[]>('/lab/critical-config');
}

// ========== 质控数据 ==========

export function getQcData(testItem?: string) {
  return api.get<QcData>('/lab/quality-control', testItem ? { testItem } : undefined);
}
