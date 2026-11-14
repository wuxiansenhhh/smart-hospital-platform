// 数字孪生模块类型定义

/** 房间类型 */
export type RoomType =
  | 'lobby'
  | 'service'
  | 'pharmacy'
  | 'clinic'
  | 'treatment'
  | 'nurse_station'
  | 'emergency_triage'
  | 'emergency_rescue'
  | 'emergency_observation'
  | 'office'
  | 'infusion'
  | 'radiology'
  | 'lab'
  | 'amenity'
  | 'restroom'
  | 'corridor';

/** 房间定义（坐标单位米，x/z 为房间中心点；颜色由 roomTypeColors 映射） */
export interface RoomDef {
  id: string;
  name: string;
  x: number;
  z: number;
  w: number;
  d: number;
  type: RoomType;
  floor?: number;
}

/** 床位状态 */
export type BedStatus = 'available' | 'occupied' | 'cleaning' | 'maintenance';

/** 床位定义 */
export interface BedDef {
  id: string;
  roomId: string;
  status: BedStatus;
  patient: string | null;
  diagnosis: string | null;
}
