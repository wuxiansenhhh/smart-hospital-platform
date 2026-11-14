// 数字孪生状态色单一真源（阶段二）
// 所有组件的颜色必须从这里取；禁止在组件内再定义状态色。
import type { BedStatus } from '../types';

/** 床位状态色（急诊演示床位） */
export const BED_STATUS_COLORS: Record<BedStatus, string> = {
  available: '#52C41A',
  occupied: '#FF4D4F',
  cleaning: '#FAAD14',
  maintenance: '#D9D9D9',
};

export const BED_STATUS_LABELS: Record<BedStatus, string> = {
  available: '空闲',
  occupied: '占用',
  cleaning: '消毒中',
  maintenance: '维护中',
};

/** 检查室/设备状态色（与 /twin/overview examRooms、/twin/equipment 状态文案一致） */
export const EXAM_STATUS_COLORS: Record<string, string> = {
  空闲: '#52c41a',
  检查中: '#cf1322',
  排队中: '#fa8c16',
};

/** 设备状态色（/twin/equipment status 枚举：IDLE/RUNNING/BUSY/MAINTENANCE/FAULT） */
export const EQUIPMENT_STATUS_COLORS: Record<string, string> = {
  IDLE: '#52c41a',
  RUNNING: '#cf1322',
  BUSY: '#fa8c16',
  MAINTENANCE: '#faad14',
  FAULT: '#cf1322',
};

/** 医生出诊状态色 */
export const DOCTOR_STATUS_COLORS: Record<string, string> = {
  出诊中: '#52c41a',
  空闲: '#1677ff',
  停诊: '#cf1322',
  休假: '#bfbfbf',
};

export const FALLBACK_STATUS_COLOR = '#8c8c8c';
