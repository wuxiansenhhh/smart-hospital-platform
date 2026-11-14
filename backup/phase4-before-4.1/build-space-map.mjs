// 数字孪生空间对象清单生成器 + 数据完整性校验（阶段二）
// 真源：frontend 静态 TS 数据 + spatial/floors/demo-1f/floor.json
// 产出：spatial/mapping/space-objects.json 与 business-map.json
// 用法：node spatial/tools/build-space-map.mjs  （exit 0 = 校验通过）
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const read = (p) => fs.readFileSync(path.join(ROOT, p), 'utf8');

const errors = [];
const warns = [];
const check = (cond, msg) => { if (!cond) errors.push(msg); };

// ---------- 1. 解析前端静态数据（TS，结构规整，正则提取） ----------
const roomsTs = read('frontend/src/pages/digitaltwin/data/floor1Rooms.ts');
const roomRe = /\{ id: '(f1-r\d+)', name: '([^']+)', x: (-?[\d.]+), z: (-?[\d.]+), w: ([\d.]+), d: ([\d.]+), type: '(\w+)' \}/g;
const rooms = [...roomsTs.matchAll(roomRe)].map((m) => ({
  id: m[1], name: m[2], x: +m[3], z: +m[4], w: +m[5], d: +m[6], type: m[7],
}));

const bedsTs = read('frontend/src/pages/digitaltwin/data/floor1Beds.ts');
const bedRe = /\{ id: '(b\d+-\d+)', roomId: '(f1-r\d+)', status: '(\w+)'/g;
const beds = [...bedsTs.matchAll(bedRe)].map((m) => ({ id: m[1], roomId: m[2], status: m[3] }));

const bldTs = read('frontend/src/pages/digitaltwin/data/buildings.ts');
const bldRe = /id: '(b-[\w-]+)',\s*name: '([^']+)',\s*shortName: '([^']+)',\s*type: '(\w+)',\s*x: (-?[\d.]+),\s*z: (-?[\d.]+),\s*w: ([\d.]+),\s*d: ([\d.]+),\s*floors: (\d+),\s*floorHeight: ([\d.]+),\s*color: '(#[0-9A-Fa-f]+)'/g;
const buildings = [...bldTs.matchAll(bldRe)].map((m) => ({
  id: m[1], name: m[2], shortName: m[3], type: m[4],
  x: +m[5], z: +m[6], w: +m[7], d: +m[8], floors: +m[9], floorHeight: +m[10], color: m[11],
}));

const floorJson = JSON.parse(read('spatial/floors/demo-1f/floor.json'));

// ---------- 2. 组装统一空间对象清单 ----------
// 命名规范：BLDG-<TYPE> / FLOOR-<BLDG>-F<n> / ROOM-F1-Rnn / BED-Bnn-nn / EQUIP-<TYPE>-001
const objects = [];
const add = (o) => objects.push({
  rotation: { x: 0, y: 0, z: 0 }, scale: { x: 1, y: 1, z: 1 }, ...o,
});

for (const b of buildings) {
  add({
    objectId: `obj-building-${b.id}`, objectType: 'building',
    buildingId: b.id, floorId: null, roomId: null,
    businessId: null, businessSource: 'static(buildings.ts)：园区空间配置，数据库无建筑实体',
    gltfName: `BLDG-${b.type.toUpperCase()}`,
    name: b.name,
    position: { x: b.x, y: 0, z: b.z },
    size: { w: b.w, d: b.d, h: +(b.floors * b.floorHeight).toFixed(1) },
    meta: { floors: b.floors, floorHeight: b.floorHeight, color: b.color },
  });
  for (let f = 1; f <= b.floors; f++) {
    add({
      objectId: `obj-floor-${b.id}-f${f}`, objectType: 'floor',
      buildingId: b.id, floorId: `${b.id}-f${f}`, roomId: null,
      businessId: null,
      businessSource: f === 1 && b.id === 'b-outpatient'
        ? 'static：唯一有房间数据的楼层（聚合演示楼层，见 business-map 说明）'
        : 'static：仅楼层结构，无房间数据（按要求不编造）',
      gltfName: `FLOOR-${b.type.toUpperCase()}-F${f}`,
      name: `${b.shortName} ${f}F`,
      position: { x: b.x, y: +((f - 1) * b.floorHeight).toFixed(1), z: b.z },
      size: { w: b.w, d: b.d, h: b.floorHeight },
    });
  }
}

// 1F 演示楼层归属：现状为聚合楼层（门诊+急诊+医技同房层），挂 b-outpatient-f1，如实标注
const DEMO_FLOOR = { buildingId: 'b-outpatient', floorId: 'b-outpatient-f1' };
for (const r of rooms) {
  add({
    objectId: `obj-room-${r.id}`, objectType: 'room',
    ...DEMO_FLOOR, roomId: r.id,
    businessId: null,
    businessSource: 'static(floor1Rooms.ts)：空间配置，数据库无房间实体；动态状态经 /twin/overview 派生',
    gltfName: `ROOM-${r.id.toUpperCase().replace('-', '-')}`,
    name: r.name,
    position: { x: r.x, y: 0, z: r.z },
    size: { w: r.w, d: r.d, h: 3.0 },
    meta: { roomType: r.type },
  });
}
// floor.json 床位精确局部坐标（房间相对位置）
const fjBeds = new Map(floorJson.beds.map((b) => [b.id.replace(/^Bed_/, ''), b]));
const roomMap = new Map(rooms.map((r) => [r.id, r]));
for (const bd of beds) {
  const fjBed = fjBeds.get(bd.id);
  const room = roomMap.get(bd.roomId);
  let bedPos = null;
  if (fjBed && room) {
    bedPos = {
      x: +(room.x + fjBed.position.x).toFixed(3),
      y: 0,
      z: +(room.z + fjBed.position.z).toFixed(3),
    };
  }
  add({
    objectId: `obj-bed-${bd.id}`, objectType: 'bed',
    ...DEMO_FLOOR, roomId: bd.roomId,
    businessId: null,
    businessSource: 'static(floor1Beds.ts) + floor.json precision beds：急诊演示床位（DB Bed 表为住院床位，不属本楼层）',
    gltfName: `BED-${bd.id.toUpperCase()}`,
    name: bd.id,
    position: bedPos,
    rotation: fjBed ? { x: 0, y: fjBed.rotation.y, z: 0 } : { x: 0, y: 0, z: 0 },
    size: { w: 2.1, d: 0.95, h: 0.6 },
    meta: { status: bd.status, placementSource: 'floor.json-precise' },
  });
}

// 设备：数据库无设备实体，状态由 ExamRequest 聚合 + /twin/equipment 派生
const EQUIP = [
  { key: 'CT', roomId: 'f1-r37', name: 'CT 扫描仪' },
  { key: 'MRI', roomId: 'f1-r38', name: 'MRI 磁共振' },
  { key: 'DR', roomId: 'f1-r36', name: 'DR 拍片机' },
  { key: 'LIS', roomId: 'f1-r42', name: '检验科流水线' },
];
for (const e of EQUIP) {
  const room = roomMap.get(e.roomId);
  const eqPos = room ? { x: room.x, y: 0, z: room.z } : null;
  add({
    objectId: `obj-equip-${e.key.toLowerCase()}`, objectType: 'equipment',
    ...DEMO_FLOOR, roomId: e.roomId,
    businessId: e.key,
    businessSource: `derived：无设备表，状态由 ExamRequest(examType/itemName) 聚合，经 /twin/overview.examRooms 与 /twin/equipment 派生`,
    gltfName: `EQUIP-${e.key}-001`,
    name: e.name,
    position: eqPos,
    size: null,
    meta: { placementSource: 'derived-for-visualization' },
  });
}

// ---------- 3. 业务映射表 ----------
const businessMap = {
  version: '2.0-stage2',
  generatedAt: new Date().toISOString(),
  notes: [
    '数据库结构与 API 未做任何改动；三维展示属性全部落在本映射层。',
    '1F 68 房间为聚合演示楼层（含门诊/急诊/医技功能），与园区 7 栋的楼层归属未一一对应，现状挂 b-outpatient-f1，待确认是否拆分。',
    'DB Bed 表（bed_no 业务编码）为住院床位，属住院楼病区，不在 1F 演示楼层；急诊 24 床为空间配置数据，状态目前静态。',
    '设备无独立实体表，状态全部由 ExamRequest/OperatingRoom 聚合派生。',
  ],
  idConventions: {
    room: { frontend: 'f1-rNN', spatialJson: 'Room_f1-rNN', gltf: 'ROOM-F1-RNN', db: '（无实体）' },
    bed: { frontend: 'bNN-nn', spatialJson: 'Bed_bNN-nn', gltf: 'BED-BNN-NN', db: '（急诊床无实体；住院床用 bed_no）' },
    building: { frontend: 'b-<type>', gltf: 'BLDG-<TYPE>', db: '（无实体）' },
    equipment: { gltf: 'EQUIP-<TYPE>-001', business: 'ExamRequest.examType/itemName → CT/MRI/DR/LIS' },
  },
  mappings: [
    { spatial: 'building/*', business: '静态 buildings.ts', liveSource: null },
    { spatial: 'room/f1-r36,37,38,42', business: 'examRooms[]（/twin/overview）', liveSource: 'ExamRequest 聚合：检查中/排队中/空闲', binding: 'EXAM_ROOM_MAP（硬编码，阶段六迁移到本映射层）' },
    { spatial: 'room/clinic*12', business: 'doctors[] 前 12 条（/twin/overview）', liveSource: 'Doctor + 当日 Visit 推导出诊状态', binding: 'TwinScene 顺序映射（脆弱，阶段六改为显式）' },
    { spatial: 'bed/b25-01~b32-04', business: '无（静态演示）', liveSource: null, binding: 'floor1Beds.ts 静态 status' },
    { spatial: 'equipment/CT,MRI,DR,LIS', business: '/twin/equipment → TwinEquipment', liveSource: 'ExamRequest + OperatingRoom 聚合', binding: 'TwinEquipment.id ↔ EQUIP-*' },
  ],
};

// ---------- 4. 数据完整性校验 ----------
check(buildings.length === 7, `建筑数=${buildings.length}，预期 7`);
check(rooms.length === 68, `1F 房间数=${rooms.length}，预期 68`);
check(beds.length === 24, `1F 床位数=${beds.length}，预期 24`);

const ids = objects.map((o) => o.objectId);
check(new Set(ids).size === ids.length, 'objectId 存在重复');
const gltfNames = objects.map((o) => o.gltfName);
check(new Set(gltfNames).size === gltfNames.length, `gltfName 存在重复：${gltfNames.filter((g, i) => gltfNames.indexOf(g) !== i)}`);

const roomIds = new Set(rooms.map((r) => r.id));
for (const bd of beds) check(roomIds.has(bd.roomId), `床位 ${bd.id} 引用了不存在的房间 ${bd.roomId}`);
for (const e of EQUIP) check(roomIds.has(e.roomId), `设备 ${e.key} 引用了不存在的房间 ${e.roomId}`);

// 与 floor.json 真源一致性（数量 + id + 坐标）
check(floorJson.rooms.length === 68, `floor.json 房间数=${floorJson.rooms.length}，预期 68`);
check(floorJson.beds.length === 24, `floor.json 床位数=${floorJson.beds.length}，预期 24`);
const fjRooms = new Map(floorJson.rooms.map((r) => [r.id.replace(/^Room_/, ''), r]));
for (const r of rooms) {
  const fj = fjRooms.get(r.id);
  if (!fj) { errors.push(`floor.json 缺少房间 ${r.id}`); continue; }
  if (fj.position.x !== r.x || fj.position.z !== r.z || fj.width !== r.w || fj.depth !== r.d) {
    errors.push(`房间 ${r.id} 坐标/尺寸与 floor.json 不一致：TS(${r.x},${r.z},${r.w},${r.d}) vs JSON(${fj.position.x},${fj.position.z},${fj.width},${fj.depth})`);
  }
}
const fjBedIds = new Set(floorJson.beds.map((b) => b.id.replace(/^Bed_/, '')));
for (const bd of beds) check(fjBedIds.has(bd.id), `floor.json 缺少床位 ${bd.id}`);

// EXAM_ROOM_MAP 目标房间存在性（TwinScene 硬编码映射）
for (const rid of ['f1-r36', 'f1-r37', 'f1-r38', 'f1-r42']) {
  check(roomIds.has(rid), `EXAM_ROOM_MAP 目标房间 ${rid} 不存在`);
}

// 坐标合理性
const xs = rooms.map((r) => r.x), zs = rooms.map((r) => r.z);
const bbox = { x: [Math.min(...xs), Math.max(...xs)], z: [Math.min(...zs), Math.max(...zs)] };
if (bbox.x[1] - bbox.x[0] > 120 || bbox.z[1] - bbox.z[0] > 120) {
  warns.push(`楼层平面跨度偏大 x=${(bbox.x[1] - bbox.x[0]).toFixed(1)}m z=${(bbox.z[1] - bbox.z[0]).toFixed(1)}m，Blender 建模注意比例`);
}

// ---------- 5. 落盘 + 报告 ----------
const outDir = path.join(ROOT, 'spatial', 'mapping');
fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(path.join(outDir, 'space-objects.json'), JSON.stringify({ version: '2.0-stage2', count: objects.length, objects }, null, 2));
fs.writeFileSync(path.join(outDir, 'business-map.json'), JSON.stringify(businessMap, null, 2));

const stats = {
  building: objects.filter((o) => o.objectType === 'building').length,
  floor: objects.filter((o) => o.objectType === 'floor').length,
  room: objects.filter((o) => o.objectType === 'room').length,
  bed: objects.filter((o) => o.objectType === 'bed').length,
  equipment: objects.filter((o) => o.objectType === 'equipment').length,
};
console.log('对象统计:', JSON.stringify(stats), '总计', objects.length);
console.log('楼层平面包围盒:', JSON.stringify(bbox));
warns.forEach((w) => console.log('WARN:', w));
if (errors.length) {
  errors.forEach((e) => console.error('FAIL:', e));
  process.exit(1);
}
console.log('VALIDATION PASSED:', ids.length, 'objects');
