// 医院园区空间配置（智慧医院 2.0：园区级 → 建筑级 → 楼层级）
// 坐标单位：米，原点为园区中心。数据驱动，供 CampusScene 渲染。

/** 建筑类型 */
export type BuildingType =
  | 'outpatient'
  | 'inpatient'
  | 'emergency'
  | 'medicalTech'
  | 'admin'
  | 'logistics'
  | 'pharmacy';

/** 楼层定义（用于建筑级下钻） */
export interface FloorDef {
  floor: number;
  name: string;
  /** 该层主要科室/功能区 */
  departments: string[];
}

/** 建筑定义 */
export interface BuildingDef {
  id: string;
  name: string;
  shortName: string;
  type: BuildingType;
  /** 园区内中心坐标 */
  x: number;
  z: number;
  /** 占地宽/深（米） */
  w: number;
  d: number;
  /** 楼层数 */
  floors: number;
  /** 每层高度（米） */
  floorHeight: number;
  /** 主体颜色 */
  color: string;
  /** 楼层详情 */
  floorDefs: FloorDef[];
}

export const buildingTypeLabel: Record<BuildingType, string> = {
  outpatient: '门诊楼',
  inpatient: '住院楼',
  emergency: '急诊楼',
  medicalTech: '医技楼',
  admin: '行政楼',
  logistics: '后勤楼',
  pharmacy: '药库/物流中心',
};

/** 医院园区 7 栋建筑 */
export const buildings: BuildingDef[] = [
  {
    id: 'b-outpatient',
    name: '门诊综合楼',
    shortName: '门诊楼',
    type: 'outpatient',
    x: -20,
    z: -12,
    w: 34,
    d: 16,
    floors: 5,
    floorHeight: 3.6,
    color: '#5B8FF9',
    floorDefs: [
      { floor: 1, name: '1F 门诊大厅/挂号/药房/影像登记/检验采血', departments: ['门诊大厅', '挂号收费', '药房', '影像登记', '检验采血'] },
      { floor: 2, name: '2F 内科/外科/儿科/妇科', departments: ['内科', '外科', '儿科', '妇科'] },
      { floor: 3, name: '3F 专科门诊/内镜中心', departments: ['专科门诊', '内镜中心', '眼科', '耳鼻喉科'] },
      { floor: 4, name: '4F 心电室/超声/日间治疗', departments: ['心电室', '超声科', '日间治疗'] },
      { floor: 5, name: '5F 行政办公/会议室', departments: ['行政办公', '会议室'] },
    ],
  },
  {
    id: 'b-inpatient',
    name: '住院大楼',
    shortName: '住院楼',
    type: 'inpatient',
    x: 16,
    z: -8,
    w: 22,
    d: 14,
    floors: 7,
    floorHeight: 3.6,
    color: '#61C0BF',
    floorDefs: [
      { floor: 1, name: '1F 住院大厅/出入院结算', departments: ['住院大厅', '出入院结算'] },
      { floor: 2, name: '2F 心内科病区', departments: ['心内科'] },
      { floor: 3, name: '3F 呼吸内科病区', departments: ['呼吸内科'] },
      { floor: 4, name: '4F 神经内科病区', departments: ['神经内科'] },
      { floor: 5, name: '5F 普外科病区', departments: ['普外科'] },
      { floor: 6, name: '6F 骨科病区', departments: ['骨科'] },
      { floor: 7, name: '7F 肿瘤科病区', departments: ['肿瘤科'] },
    ],
  },
  {
    id: 'b-emergency',
    name: '急诊急救中心',
    shortName: '急诊楼',
    type: 'emergency',
    x: -18,
    z: 20,
    w: 20,
    d: 12,
    floors: 2,
    floorHeight: 3.8,
    color: '#F759AB',
    floorDefs: [
      { floor: 1, name: '1F 急诊分诊/抢救室/留观室', departments: ['急诊分诊', '抢救室', '留观室'] },
      { floor: 2, name: '2F 急诊病房/观察区', departments: ['急诊病房', '观察区'] },
    ],
  },
  {
    id: 'b-medicaltech',
    name: '医技楼',
    shortName: '医技楼',
    type: 'medicalTech',
    x: 4,
    z: 12,
    w: 24,
    d: 12,
    floors: 3,
    floorHeight: 4.0,
    color: '#5AD8A6',
    floorDefs: [
      { floor: 1, name: '1F 影像科/CT/MRI/DR', departments: ['影像科', 'CT', 'MRI', 'DR'] },
      { floor: 2, name: '2F 检验科/病理科', departments: ['检验科', '病理科'] },
      { floor: 3, name: '3F 手术中心/麻醉', departments: ['手术中心', '麻醉科', 'PACU'] },
    ],
  },
  {
    id: 'b-admin',
    name: '行政办公楼',
    shortName: '行政楼',
    type: 'admin',
    x: 28,
    z: 14,
    w: 14,
    d: 10,
    floors: 4,
    floorHeight: 3.6,
    color: '#D3A2FF',
    floorDefs: [
      { floor: 1, name: '1F 大厅/接待', departments: ['行政大厅'] },
      { floor: 2, name: '2F 办公室', departments: ['院长办', '院办'] },
      { floor: 3, name: '3F 财务/人事', departments: ['财务科', '人事科'] },
      { floor: 4, name: '4F 信息中心', departments: ['信息中心', '病案室'] },
    ],
  },
  {
    id: 'b-logistics',
    name: '后勤保障楼',
    shortName: '后勤楼',
    type: 'logistics',
    x: -30,
    z: 6,
    w: 16,
    d: 10,
    floors: 3,
    floorHeight: 3.6,
    color: '#FFD666',
    floorDefs: [
      { floor: 1, name: '1F 食堂/洗衣房', departments: ['食堂', '洗衣房'] },
      { floor: 2, name: '2F 设备科/维修', departments: ['设备科', '维修组'] },
      { floor: 3, name: '3F 库房', departments: ['总务库房'] },
    ],
  },
  {
    id: 'b-pharmacy',
    name: '药库物流中心',
    shortName: '药库',
    type: 'pharmacy',
    x: 8,
    z: -22,
    w: 18,
    d: 10,
    floors: 2,
    floorHeight: 4.2,
    color: '#F6BD16',
    floorDefs: [
      { floor: 1, name: '1F 药品收发/冷库', departments: ['药品收发', '冷藏库'] },
      { floor: 2, name: '2F 药品仓储', departments: ['药品仓储', '物流调度'] },
    ],
  },
];
