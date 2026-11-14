// 1F 门诊+急诊 房间布局数据（坐标单位：米，原点为建筑中心，互不重叠）
import type { RoomDef, RoomType } from '../types';

/** 房间类型 → 颜色映射 */
export const roomTypeColors: Record<RoomType, string> = {
  lobby: '#E6F7FF',
  clinic: '#D6E4FF',
  emergency_rescue: '#CF1322',
  emergency_observation: '#FFE6E6',
  nurse_station: '#FFD591',
  radiology: '#E6F7FF',
  lab: '#F0F5FF',
  service: '#B7EB8F',
  infusion: '#F9F0FF',
  office: '#F4F4F4',
  restroom: '#F4F4F4',
  amenity: '#F4F4F4',
  corridor: '#F0F0F0',
  treatment: '#FFE6E6',
  pharmacy: '#FFF7E6',
  emergency_triage: '#FFCCC7',
};

/** 房间类型 → 中文标签 */
export const roomTypeLabels: Record<RoomType, string> = {
  lobby: '大厅',
  clinic: '诊室',
  emergency_rescue: '抢救室',
  emergency_observation: '留观室',
  nurse_station: '护士站',
  radiology: '影像科',
  lab: '检验科',
  service: '服务窗口',
  infusion: '输液区',
  office: '办公室',
  restroom: '卫生间',
  amenity: '公共设施',
  corridor: '走廊',
  treatment: '治疗室',
  pharmacy: '药房',
  emergency_triage: '分诊台',
};

/** 1F 房间数据（68 个房间，f1-r01~f1-r68；r63~r68 为候诊/连廊补充区） */
export const rooms: RoomDef[] = [
  // ===== A. 门诊大厅区域 =====
  { id: 'f1-r01', name: '门诊大厅', x: -16, z: -8, w: 20, d: 12, type: 'lobby' },
  { id: 'f1-r02', name: '挂号收费窗口 1', x: -24, z: -14, w: 3, d: 2, type: 'service' },
  { id: 'f1-r03', name: '挂号收费窗口 2', x: -20, z: -14, w: 3, d: 2, type: 'service' },
  { id: 'f1-r04', name: '挂号收费窗口 3', x: -16, z: -14, w: 3, d: 2, type: 'service' },
  { id: 'f1-r05', name: '挂号收费窗口 4', x: -12, z: -14, w: 3, d: 2, type: 'service' },
  { id: 'f1-r06', name: '药房', x: -26, z: -8, w: 8, d: 5, type: 'pharmacy' },
  { id: 'f1-r07', name: '药房取药窗口', x: -26, z: -4, w: 8, d: 2, type: 'service' },

  // ===== B. 内科诊区 =====
  { id: 'f1-r08', name: '内科诊室 1', x: 8, z: -16, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r09', name: '内科诊室 2', x: 14, z: -16, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r10', name: '内科诊室 3', x: 20, z: -16, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r11', name: '内科诊室 4', x: 8, z: -10, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r12', name: '内科诊室 5', x: 14, z: -10, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r13', name: '内科诊室 6', x: 20, z: -10, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r14', name: '内科治疗室', x: 8, z: -4, w: 4, d: 4, type: 'treatment' },
  { id: 'f1-r15', name: '内科护士站', x: 14, z: -4, w: 4, d: 3, type: 'nurse_station' },

  // ===== C. 外科诊区 =====
  { id: 'f1-r16', name: '外科诊室 1', x: 8, z: 2, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r17', name: '外科诊室 2', x: 14, z: 2, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r18', name: '外科诊室 3', x: 20, z: 2, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r19', name: '外科诊室 4', x: 8, z: 8, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r20', name: '外科诊室 5', x: 14, z: 8, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r21', name: '外科诊室 6', x: 20, z: 8, w: 4, d: 4, type: 'clinic' },
  { id: 'f1-r22', name: '外科换药室', x: 8, z: 14, w: 4, d: 4, type: 'treatment' },
  { id: 'f1-r23', name: '外科护士站', x: 14, z: 14, w: 4, d: 3, type: 'nurse_station' },

  // ===== D. 急诊科 =====
  { id: 'f1-r24', name: '急诊分诊台', x: -26, z: 16, w: 4, d: 3, type: 'emergency_triage' },
  { id: 'f1-r25', name: '抢救室 1', x: -24, z: 20, w: 5, d: 5, type: 'emergency_rescue' },
  { id: 'f1-r26', name: '抢救室 2', x: -16, z: 20, w: 5, d: 5, type: 'emergency_rescue' },
  { id: 'f1-r27', name: '抢救室 3', x: -24, z: 27, w: 5, d: 5, type: 'emergency_rescue' },
  { id: 'f1-r28', name: '抢救室 4', x: -16, z: 27, w: 5, d: 5, type: 'emergency_rescue' },
  { id: 'f1-r29', name: '留观室 1', x: -8, z: 20, w: 4, d: 6, type: 'emergency_observation' },
  { id: 'f1-r30', name: '留观室 2', x: -8, z: 27, w: 4, d: 6, type: 'emergency_observation' },
  { id: 'f1-r31', name: '留观室 3', x: -2, z: 20, w: 4, d: 6, type: 'emergency_observation' },
  { id: 'f1-r32', name: '留观室 4', x: -2, z: 27, w: 4, d: 6, type: 'emergency_observation' },
  { id: 'f1-r33', name: '急诊护士站', x: -20, z: 24, w: 3, d: 2, type: 'nurse_station' },
  { id: 'f1-r34', name: '急诊治疗室', x: -12, z: 16, w: 4, d: 4, type: 'treatment' },
  { id: 'f1-r35', name: '急诊医生办公室', x: -26, z: 14, w: 4, d: 3, type: 'office' },

  // ===== E. 影像科 =====
  { id: 'f1-r36', name: 'DR 检查室', x: -24, z: -18, w: 6, d: 6, type: 'radiology' },
  { id: 'f1-r37', name: 'CT 检查室', x: -16, z: -18, w: 6, d: 6, type: 'radiology' },
  { id: 'f1-r38', name: 'MRI 检查室', x: -8, z: -18, w: 6, d: 6, type: 'radiology' },
  { id: 'f1-r39', name: '影像登记处', x: -26, z: -14, w: 4, d: 4, type: 'service' },
  { id: 'f1-r40', name: '影像科阅片室', x: -20, z: -14, w: 4, d: 4, type: 'office' },
  { id: 'f1-r41', name: '影像科报告室', x: -14, z: -14, w: 4, d: 4, type: 'office' },

  // ===== F. 检验科 =====
  { id: 'f1-r42', name: '检验科采血室', x: -26, z: -6, w: 4, d: 4, type: 'lab' },
  { id: 'f1-r43', name: '检验科生化室', x: -20, z: -6, w: 4, d: 4, type: 'lab' },
  { id: 'f1-r44', name: '检验科免疫室', x: -14, z: -6, w: 4, d: 4, type: 'lab' },
  { id: 'f1-r45', name: '检验科体液室', x: -26, z: 0, w: 4, d: 4, type: 'lab' },
  { id: 'f1-r46', name: '检验科微生物室', x: -20, z: 0, w: 4, d: 4, type: 'lab' },
  { id: 'f1-r47', name: '检验科报告发放', x: -14, z: 0, w: 4, d: 3, type: 'service' },

  // ===== G. 输液区 =====
  { id: 'f1-r48', name: '输液大厅', x: 0, z: -4, w: 10, d: 8, type: 'infusion' },
  { id: 'f1-r49', name: '输液配药室', x: 4, z: -8, w: 4, d: 3, type: 'service' },

  // ===== H. 公共服务区域 =====
  { id: 'f1-r50', name: '茶水间', x: 30, z: -4, w: 4, d: 3, type: 'amenity' },
  { id: 'f1-r51', name: '卫生间（男）', x: 34, z: -4, w: 3, d: 4, type: 'restroom' },
  { id: 'f1-r52', name: '卫生间（女）', x: 34, z: 0, w: 3, d: 4, type: 'restroom' },
  { id: 'f1-r53', name: '无障碍卫生间', x: 30, z: 6, w: 3, d: 3, type: 'restroom' },
  { id: 'f1-r54', name: '医患沟通室', x: 30, z: 10, w: 4, d: 4, type: 'office' },

  // ===== I. 走廊 =====
  { id: 'f1-r55', name: '主走廊', x: 28, z: 4, w: 4, d: 36, type: 'corridor' },
  { id: 'f1-r56', name: '横向走廊 A', x: -12, z: -10, w: 44, d: 3, type: 'corridor' },
  { id: 'f1-r57', name: '横向走廊 B', x: -12, z: 4, w: 44, d: 3, type: 'corridor' },
  { id: 'f1-r58', name: '横向走廊 C', x: -12, z: 16, w: 30, d: 3, type: 'corridor' },
  { id: 'f1-r59', name: '急诊专用走廊', x: -22, z: 18, w: 18, d: 3, type: 'corridor' },

  // ===== 补充公共服务（补齐至 62 个房间）=====
  { id: 'f1-r60', name: '母婴室', x: 30, z: -8, w: 4, d: 3, type: 'amenity' },
  { id: 'f1-r61', name: '自助服务区', x: 34, z: -8, w: 3, d: 3, type: 'service' },
  { id: 'f1-r62', name: '安保值班室', x: 36, z: 10, w: 3, d: 3, type: 'office' },

  // ===== 补充：候诊与连廊（填补楼层空区，使平面铺满）=====
  { id: 'f1-r63', name: '中央候诊厅', x: -4, z: 10, w: 20, d: 8, type: 'lobby' },
  { id: 'f1-r64', name: '儿科候诊区', x: 12, z: 22, w: 16, d: 10, type: 'lobby' },
  { id: 'f1-r65', name: '家属休息区', x: 23.5, z: 22, w: 5, d: 12, type: 'lobby' },
  { id: 'f1-r66', name: '电梯厅', x: 24, z: -2, w: 4, d: 10, type: 'corridor' },
  { id: 'f1-r67', name: '检验科候诊区', x: -21, z: 10, w: 10, d: 4, type: 'lobby' },
  { id: 'f1-r68', name: '医疗街连廊', x: 24, z: 10, w: 4, d: 14, type: 'corridor' },
];

/** 按区域分组的房间（用于左侧列表分组展示） */
export const roomsByArea: Record<string, RoomDef[]> = {
  门诊大厅: rooms.slice(0, 7),
  内科诊区: rooms.slice(7, 15),
  外科诊区: rooms.slice(15, 23),
  急诊科: rooms.slice(23, 35),
  影像科: rooms.slice(35, 41),
  检验科: rooms.slice(41, 47),
  输液区: rooms.slice(47, 49),
  公共服务区: rooms.slice(49, 54).concat(rooms.slice(59, 62)),
  走廊: rooms.slice(54, 59),
  候诊与连廊: rooms.slice(62),
};
