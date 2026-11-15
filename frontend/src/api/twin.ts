// 数字孪生运营数据 API
import { api } from './client';
import type { Bed } from './types';

export interface TwinKpi {
  todayRegistrations: number;
  waitingCount: number;
  visitingCount: number;
  todayExams: number;
  emergencyOccupancy: number;
}

export interface TwinDoctor {
  doctorId: number;
  name: string;
  title: string;
  deptName: string;
  status: string;
}

export interface TwinExamRoom {
  roomType: string;
  name: string;
  status: string;
  queueCount: number;
  totalToday: number;
}

export interface TwinAlert {
  level: 'red' | 'orange' | 'yellow';
  message: string;
  targetRoomId: string;
}

export interface TwinTrendPoint {
  date: string;
  count: number;
}

export interface TwinDeptRank {
  deptName: string;
  count: number;
}

export interface TwinOverview {
  kpi: TwinKpi;
  doctors: TwinDoctor[];
  examRooms: TwinExamRoom[];
  beds: Bed[];
  alerts: TwinAlert[];
  trend: TwinTrendPoint[];
  deptRank: TwinDeptRank[];
}

/** 获取数字孪生运营聚合数据 */
export function getTwinOverview() {
  return api.get<TwinOverview>('/twin/overview');
}

// ============ 智慧医院 2.0：设备层 / 事件流 / 运营指标 / 患者空间位置 ============

export interface TwinEquipment {
  id: string;
  name: string;
  type: string;
  location: string;
  status: 'IDLE' | 'RUNNING' | 'BUSY' | 'MAINTENANCE' | 'FAULT';
  statusLabel: string;
  queueCount: number;
  todayCount: number;
}

export interface TwinEvent {
  eventType: string;
  label: string;
  patientId?: number;
  deptId?: number;
  timestamp: string;
  severity: 'info' | 'warning' | 'critical';
  payload?: string;
}

export interface TwinMetrics {
  totalBeds: number;
  occupiedBeds: number;
  emptyBeds: number;
  bedOccupancy: number;
  todayOutpatient: number;
  waiting: number;
  emergencyCount: number;
  rescuing: number;
  inHospital: number;
  todayAdmitted: number;
  todayDischarged: number;
  inProgressSurgeries: number;
  todaySurgeries: number;
  todayExams: number;
  criticalPending: number;
  nearExpiryDrugs: number;
  lowStockDrugs: number;
  todayIncome: number;
}

export interface TwinPatient {
  patientId: number;
  name: string;
  category: 'inpatient' | 'rescue' | 'observation' | 'emergency';
  building: string;
  floor: number;
  location: string;
  diagnosis: string;
  doctorId?: number;
}

export function getTwinEquipment() {
  return api.get<TwinEquipment[]>('/twin/equipment');
}

export function getTwinEvents() {
  return api.get<TwinEvent[]>('/twin/events');
}

export function getTwinMetrics() {
  return api.get<TwinMetrics>('/twin/metrics');
}

export function getTwinPatients() {
  return api.get<TwinPatient[]>('/twin/patients');
}

// ============ 阶段 6.1：急诊留观床位业务数据（只读） ============

export interface TwinObservationBedRecord {
  /** 业务床号（EmergencyObservation.bedNo），可能为 null（未填床号） */
  bedNo: string | null;
  /** 业务状态枚举名，当前仅 OBSERVING 视为在观 */
  status: string;
  statusLabel: string;
  admitTime: string | null;
  dischargeTime: string | null;
}

export interface TwinObservationBeds {
  sourceEntity: string;
  sourceField: string;
  /** dev-seed-sample：开发环境样例数据，非生产数据 */
  dataScope: string;
  syncedAt: string;
  totalRecordCount: number;
  activeObservationCount: number;
  unassignedBedNoCount: number;
  activeBedNos: string[];
  duplicateActiveBedNos: string[];
  records: TwinObservationBedRecord[];
  stateSemantics: string;
  privacy: string;
}

/** 获取急诊留观床位只读业务数据（不含患者个人信息） */
export function getTwinObservationBeds() {
  return api.get<TwinObservationBeds>('/twin/observation-beds');
}
