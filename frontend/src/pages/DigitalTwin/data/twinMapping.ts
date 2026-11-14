// 业务 ID ↔ 三维对象 映射层（阶段二）
// 与 spatial/mapping/space-objects.json 同步；改动后必须重跑
// node spatial/tools/build-space-map.mjs 且校验通过。

/** 房间 ID → GLB 对象名：f1-r37 → ROOM-F1-R37 */
export const roomGltfName = (roomId: string): string =>
  `ROOM-${roomId.toUpperCase()}`;

/** 床位 ID → GLB 对象名：b25-01 → BED-B25-01 */
export const bedGltfName = (bedId: string): string =>
  `BED-${bedId.toUpperCase()}`;

/** 建筑 ID → GLB 对象名：b-outpatient → BLDG-OUTPATIENT */
export const buildingGltfName = (buildingId: string): string =>
  `BLDG-${buildingId.replace(/^b-/, '').toUpperCase()}`;

/** floor.json 使用 Room_/Bed_ 前缀，前端 TS 不带；跨真源查询时统一 strip */
export const stripSpatialPrefix = (spatialId: string): string =>
  spatialId.replace(/^(Room_|Bed_)/, '');

/** 检查设备 ↔ 房间绑定（真源；TwinScene 的 EXAM_ROOM_MAP 已迁移到这里） */
export interface ExamRoomBinding {
  /** 业务设备类型（/twin/overview examRooms.roomType、/twin/equipment 聚合键） */
  equipment: 'CT' | 'MRI' | 'DR' | '检验';
  /** GLB 设备对象名 */
  gltfName: string;
  /** 所在房间 */
  roomId: string;
}

export const EXAM_ROOM_BINDINGS: ExamRoomBinding[] = [
  { equipment: 'CT', gltfName: 'EQUIP-CT-001', roomId: 'f1-r37' },
  { equipment: 'MRI', gltfName: 'EQUIP-MRI-001', roomId: 'f1-r38' },
  { equipment: 'DR', gltfName: 'EQUIP-DR-001', roomId: 'f1-r36' },
  { equipment: '检验', gltfName: 'EQUIP-LIS-001', roomId: 'f1-r42' },
];

/** 兼容旧调用：equipment → roomId（原 TwinScene EXAM_ROOM_MAP） */
export const examRoomIdOf = (equipment: string): string | undefined =>
  EXAM_ROOM_BINDINGS.find((b) => b.equipment === equipment)?.roomId;

/** 1F 演示楼层的归属（聚合楼层现状，见 spatial/mapping/README.md 第 4 节） */
export const DEMO_FLOOR = {
  buildingId: 'b-outpatient',
  floorId: 'b-outpatient-f1',
} as const;
