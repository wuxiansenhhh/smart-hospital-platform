import { api } from './client';

/**
 * 合理用药监测 API：药物相互作用 + 剂量上限 + 过敏史审核。
 */

export interface DrugCheckWarning {
  severity: 'HIGH' | 'MEDIUM' | 'LOW';
  drugA: string;
  drugB?: string;
  mechanism?: string;
  recommendation?: string;
  message?: string;
}

export interface DrugCheckResult {
  hasHigh: boolean;
  hasWarning: boolean;
  warnings: DrugCheckWarning[];
}

export interface DrugCheckItem {
  drugId: number;
  dailyDoseMg?: number;
}

/** 仅相互作用（老接口兼容） */
export const checkDrugInteractions = (drugIds: number[]) =>
  api.get<DrugCheckResult>('/drug-check/interactions', {
    params: { drugIds },
    paramsSerializer: { indexes: null },
  });

/** 全量审核：相互作用 + 剂量上限 + 过敏史（需 patientId） */
export const checkAll = (patientId: number | null, items: DrugCheckItem[]) =>
  api.post<DrugCheckResult>('/drug-check/check-all', {
    patientId,
    items,
  });
