// 医院运营中心（Hospital IOC）API
import { api } from './client';

export interface HospitalPortrait {
  healthcareOperations: number;
  resourceHealth: number;
  facilityHealth: number;
  emergencyPressure: number;
  examPressure: number;
}

export interface ResourcePressureItem {
  name: string;
  value: number;
  level: '正常' | '注意' | '紧张' | '严重';
  buildingId: string;
  floor: number;
  location: string;
}

export interface HospitalOverview {
  metrics: {
    totalBeds: number;
    occupiedBeds: number;
    bedOccupancy: number;
    emergencyTotal: number;
    rescuing: number;
    inHospital: number;
    examsQueued: number;
    equipmentFault: number;
  };
  portrait: HospitalPortrait;
  resourcePressure: ResourcePressureItem[];
}

export const getHospitalOverview = () => api.get<HospitalOverview>('/hospital/overview');
