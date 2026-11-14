import { api } from './client';

/** 历史数据点 */
export interface ForecastHistoryPoint {
  date: string; // YYYY-MM-DD
  value: number;
  isWeekend?: boolean;
}

/** AI 预测结果 */
export interface ForecastAIResult {
  aiAvailable: boolean;
  status: string;
  forecastDates?: string[];
  predictions?: number[];
  lowerBound?: number[];
  upperBound?: number[];
  ensemble?: string;
  note?: string;
  message?: string;
  /** AI 不可用时的朴素预测兜底 */
  fallback?: {
    forecastDates: string[];
    predictions: number[];
    lowerBound: number[];
    upperBound: number[];
  };
}

/** 完整预测响应 */
export interface ForecastResponse {
  target: 'outpatient' | 'bed' | 'drug';
  label: string;
  unit: string;
  drugId?: number;
  history: ForecastHistoryPoint[];
  forecast: ForecastAIResult;
}

/** 一次返回多个预测（驾驶舱用） */
export interface ForecastOverview {
  outpatient: ForecastResponse;
  bed: ForecastResponse;
}

/** 门诊量预测 */
export const getOutpatientForecast = (days = 7) =>
  api.get<ForecastResponse>(`/forecast/outpatient`, { days });

/** 床位占用预测 */
export const getBedForecast = () =>
  api.get<ForecastResponse>('/forecast/bed');

/** 药品需求预测 */
export const getDrugForecast = (drugId: number, drugName?: string) =>
  api.get<ForecastResponse>(`/forecast/drug/${drugId}`, { drugName });

/** 预测概览（门诊 + 床位，驾驶舱用） */
export const getForecastOverview = () =>
  api.get<ForecastOverview>('/forecast/overview');
