// 业务 ID ↔ 三维对象 映射层（阶段二；阶段 5.2 增加设备跨系统身份绑定）
// 房间/床位与 spatial/mapping/space-objects.json 同步；改动后必须重跑
// node spatial/tools/build-space-map.mjs 且校验通过。
// 设备身份以 equipmentBindings.json 为唯一真源，改动后必须重跑
// node spatial/tools/verify-equipment-binding.mjs 且校验通过。
// 留观床位身份以 bedBindings.json 为唯一真源（阶段 6.1），改动后必须重跑
// node spatial/tools/verify-bed-binding.mjs 且校验通过。

import equipmentBindings from './equipmentBindings.json';
import bedBindings from './bedBindings.json';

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

/**
 * 设备跨系统身份绑定（唯一真源：equipmentBindings.json）。
 * 三维对象身份（objectId）↔ 空间映射身份（gltfName / spatialBusinessId）
 * ↔ 后端业务身份（businessEquipmentId）三者显式登记，禁止推断。
 */
export interface EquipmentBinding {
  /** GLB 设备根节点 extras.objectId；组件节点的 targetObjectId 与之相同 */
  objectId: string;
  /** GLB 对象名（组件节点 displayName 前缀），空间映射层 gltfName */
  gltfName: string;
  /** space-objects.json 的 businessId（空间映射层业务标识） */
  spatialBusinessId: string;
  /** /twin/overview examRooms 的 roomType 键（检查室聚合） */
  examRoomType: string;
  /** 后端 /api/twin/equipment 的 TwinEquipment.id；null 表示后端暂无对应记录 */
  businessEquipmentId: string | null;
  /** 所属房间（空间映射真源） */
  roomId: string;
  /** 设备展示名称（空间映射真源） */
  displayName: string;
  /** 设备类型（面板展示） */
  equipmentType: string;
}

export const EQUIPMENT_BINDINGS: EquipmentBinding[] =
  equipmentBindings.bindings as EquipmentBinding[];

/** 兼容旧调用：examRooms.roomType → roomId（原 TwinScene EXAM_ROOM_MAP） */
export const examRoomIdOf = (examRoomType: string): string | undefined =>
  EQUIPMENT_BINDINGS.find((b) => b.examRoomType === examRoomType)?.roomId;

/**
 * 拾取结果是否为设备对象。
 * 只看 GLB extras 的语义类型（objectType/equipmentId），不做名称推断。
 */
export const isEquipmentPick = (
  picked: Record<string, unknown> | null | undefined,
): boolean =>
  !!picked &&
  (picked.objectType === 'equipment' || typeof picked.equipmentId === 'string');

/**
 * 从拾取结果解析设备绑定。
 * 解析顺序固定：GLB objectId → targetObjectId → GLB 对象名（displayName 精确匹配）。
 * 三者都是 GLB 内的稳定资产标识，不使用业务显示名称推测、数组下标或模糊包含。
 */
export function resolveEquipmentBinding(
  picked: Record<string, unknown> | null | undefined,
): EquipmentBinding | undefined {
  if (!picked) return undefined;
  const objectIds = [picked.objectId, picked.targetObjectId].filter(
    (v): v is string => typeof v === 'string' && v.length > 0,
  );
  const byObjectId = EQUIPMENT_BINDINGS.find((b) => objectIds.includes(b.objectId));
  if (byObjectId) return byObjectId;
  // 兜底：组件节点 displayName 为 GLB 对象名（EQUIP-CT-001），精确匹配而非包含匹配
  const gltfName = typeof picked.displayName === 'string' ? picked.displayName : '';
  return EQUIPMENT_BINDINGS.find((b) => b.gltfName === gltfName);
}

/** 1F 演示楼层的归属（聚合楼层现状，见 spatial/mapping/README.md 第 4 节） */
export const DEMO_FLOOR = {
  buildingId: 'b-outpatient',
  floorId: 'b-outpatient-f1',
} as const;

// ============ 阶段 6.1：急诊留观床位空间 ↔ 业务绑定 ============

/** 绑定状态：BOUND 表示有可追溯证据；UNCONFIRMED 表示尚未证实，禁止展示业务状态 */
export type BedBindingStatus = 'BOUND' | 'UNCONFIRMED';

/**
 * 留观床位空间 ↔ 业务绑定（唯一真源：bedBindings.json）。
 * sceneBedId（三维床位）↔ bedNo（EmergencyObservation.bedNo）显式登记，禁止推断。
 */
export interface BedBinding {
  /** 三维床位 ID，如 b29-01 */
  sceneBedId: string;
  /** GLB 根节点 extras.objectId */
  objectId: string;
  /** GLB 对象名 / 空间映射 gltfName，如 BED-B29-01 */
  gltfName: string;
  /** 所属房间 ID */
  roomId: string;
  /** 床位类型：OBSERVATION（留观）/ RESCUE（抢救，当前不登记） */
  bedType: string;
  /** 业务床号（EmergencyObservation.bedNo）；未证实时为 null */
  bedNo: string | null;
  /** 绑定状态 */
  bindingStatus: BedBindingStatus;
  /** 业务来源实体 */
  sourceEntity: string;
  /** 业务字段 */
  sourceField: string;
  /** 确认/未确认依据说明 */
  evidence?: string;
}

export const BED_BINDINGS: BedBinding[] = bedBindings.bindings as BedBinding[];

/** 按三维床位 ID 精确解析绑定记录（不做名称或下标推断） */
export const resolveBedBinding = (bedId: string): BedBinding | undefined =>
  BED_BINDINGS.find((b) => b.sceneBedId === bedId);

/** 已确认的业务床号（仅 BOUND 记录参与后端数据匹配） */
export const boundBedNoOf = (binding: BedBinding): string | null =>
  binding.bindingStatus === 'BOUND' && binding.bedNo ? binding.bedNo : null;
