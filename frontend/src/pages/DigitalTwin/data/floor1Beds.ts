// 1F 床位数据（仅急诊抢救室和留观室有床位）
import type { BedDef } from '../types';
import { BED_STATUS_COLORS, BED_STATUS_LABELS } from './twinTheme';

/** 床位状态 → 颜色映射（统一引用 twinTheme 单一真源） */
export const bedStatusColor = BED_STATUS_COLORS;

/** 床位状态 → 中文标签（统一引用 twinTheme 单一真源） */
export const bedStatusLabel = BED_STATUS_LABELS;

/** 1F 床位数据（24 张床：抢救室 8 张 + 留观室 16 张） */
export const beds: BedDef[] = [
  // 抢救室 1 (f1-r25) —— 2 张床
  { id: 'b25-01', roomId: 'f1-r25', status: 'occupied', patient: '王大力', diagnosis: '急性心肌梗死' },
  { id: 'b25-02', roomId: 'f1-r25', status: 'available', patient: null, diagnosis: null },

  // 抢救室 2 (f1-r26) —— 2 张床
  { id: 'b26-01', roomId: 'f1-r26', status: 'occupied', patient: '李秀英', diagnosis: '脑卒中' },
  { id: 'b26-02', roomId: 'f1-r26', status: 'cleaning', patient: null, diagnosis: null },

  // 抢救室 3 (f1-r27) —— 2 张床
  { id: 'b27-01', roomId: 'f1-r27', status: 'occupied', patient: '孙立', diagnosis: '急性心肌梗死' },
  { id: 'b27-02', roomId: 'f1-r27', status: 'available', patient: null, diagnosis: null },

  // 抢救室 4 (f1-r28) —— 2 张床
  { id: 'b28-01', roomId: 'f1-r28', status: 'occupied', patient: '赵明', diagnosis: '过敏性休克' },
  { id: 'b28-02', roomId: 'f1-r28', status: 'available', patient: null, diagnosis: null },

  // 留观室 1 (f1-r29) —— 4 张床
  { id: 'b29-01', roomId: 'f1-r29', status: 'occupied', patient: '刘丽', diagnosis: '急性胃肠炎' },
  { id: 'b29-02', roomId: 'f1-r29', status: 'occupied', patient: '陈刚', diagnosis: '泌尿系感染' },
  { id: 'b29-03', roomId: 'f1-r29', status: 'available', patient: null, diagnosis: null },
  { id: 'b29-04', roomId: 'f1-r29', status: 'available', patient: null, diagnosis: null },

  // 留观室 2 (f1-r30) —— 4 张床
  { id: 'b30-01', roomId: 'f1-r30', status: 'occupied', patient: '张华', diagnosis: '糖尿病酮症' },
  { id: 'b30-02', roomId: 'f1-r30', status: 'occupied', patient: '周涛', diagnosis: '急性胰腺炎' },
  { id: 'b30-03', roomId: 'f1-r30', status: 'available', patient: null, diagnosis: null },
  { id: 'b30-04', roomId: 'f1-r30', status: 'available', patient: null, diagnosis: null },

  // 留观室 3 (f1-r31) —— 4 张床
  { id: 'b31-01', roomId: 'f1-r31', status: 'occupied', patient: '王芳', diagnosis: '急性支气管炎' },
  { id: 'b31-02', roomId: 'f1-r31', status: 'occupied', patient: '吴敏', diagnosis: '社区获得性肺炎' },
  { id: 'b31-03', roomId: 'f1-r31', status: 'available', patient: null, diagnosis: null },
  { id: 'b31-04', roomId: 'f1-r31', status: 'available', patient: null, diagnosis: null },

  // 留观室 4 (f1-r32) —— 4 张床
  { id: 'b32-01', roomId: 'f1-r32', status: 'available', patient: null, diagnosis: null },
  { id: 'b32-02', roomId: 'f1-r32', status: 'available', patient: null, diagnosis: null },
  { id: 'b32-03', roomId: 'f1-r32', status: 'available', patient: null, diagnosis: null },
  { id: 'b32-04', roomId: 'f1-r32', status: 'available', patient: null, diagnosis: null },
];
