// 阶段 4.1：1F 演示楼层摆放求解器（床位 / 医疗设备）
// 输入真源：spatial/floors/demo-1f/floor.json（房间尺寸、门朝向、床位原有局部坐标）
// 输出：
//   1) floor.json  —— 24 张床的局部坐标按几何约束逐床重算（床体尺寸保持 2.1 × 0.95）
//   2) spatial/mapping/derived-placement.json —— 4 台设备的推导位置（room 中心改为靠墙）
// 用法：node spatial/tools/fit-floor-placement.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const FLOOR_JSON = path.join(ROOT, 'spatial/floors/demo-1f/floor.json');
const OUT_JSON = path.join(ROOT, 'spatial/mapping/derived-placement.json');

// 床体几何（与 Blender build_bed 一致）：长 2.1 沿 z，主体宽 1.0 沿 x
// 附属件：床头柜在 +x 0.78 处（半宽 0.26 → 右缘 +1.04），监护仪 +x 0.78，输液架 -x 0.55
export const BED = { len: 2.1, wid: 1.0, leftExt: 0.57, rightExt: 1.04 };
// 净距目标：距墙内表面 0.10m；墙厚取自每个房间 wallThickness，墙体以边界线为中心
const WALL_GAP = 0.10;
const wallClear = (room) => WALL_GAP + (room.wallThickness ?? 0.12) / 2;
const BED_GAP = 0.30;      // 床与床之间的最小净距
const ROW_AISLE = 0.60;    // 两排床之间的通道
const DOOR_LEAF = 0.90;    // 门扇宽度（门洞 0.9，开启区深度按门扇宽度计）
const DOOR_HALF = 0.45;

// getDoorSide 唯一真源：builders.ts L72-105（逐行复制）
const CORRIDORS = [
  { cx: -12, cz: -10, hw: 22, hd: 1.5 },
  { cx: -12, cz: 4, hw: 22, hd: 1.5 },
  { cx: -12, cz: 16, hw: 15, hd: 1.5 },
  { cx: 28, cz: 4, hw: 2, hd: 18 },
  { cx: -22, cz: 18, hw: 9, hd: 1.5 },
];
const distPointRect = (px, pz, r) =>
  Math.hypot(Math.max(Math.abs(px - r.cx) - r.hw, 0), Math.max(Math.abs(pz - r.cz) - r.hd, 0));
function getDoorSide(x, z, w, d) {
  const mids = {
    north: [x, z - d / 2], south: [x, z + d / 2],
    east: [x + w / 2, z], west: [x - w / 2, z],
  };
  let best = 'south', bestDist = 1e9;
  for (const side of Object.keys(mids)) {
    const [px, pz] = mids[side];
    let dd = 1e9;
    for (const c of CORRIDORS) dd = Math.min(dd, distPointRect(px, pz, c));
    if (dd < bestDist) { bestDist = dd; best = side; }
  }
  return best;
}
const OPPOSITE = { north: 'south', south: 'north', east: 'west', west: 'east' };

const floor = JSON.parse(fs.readFileSync(FLOOR_JSON, 'utf8'));
const rooms = new Map(floor.rooms.map((r) => [r.id.replace(/^Room_/, ''), r]));
const roomBox = (r) => ({
  minX: r.position.x - r.width / 2, maxX: r.position.x + r.width / 2,
  minZ: r.position.z - r.depth / 2, maxZ: r.position.z + r.depth / 2,
});

// ---------- 床位 ----------
// 规则：床头贴“背门墙”（门对面墙），床长沿进深方向；4 床房 2 列 × 2 排
const bedRooms = new Map();
for (const b of floor.beds) {
  const rid = b.roomId.replace(/^Room_/, '');
  if (!bedRooms.has(rid)) bedRooms.set(rid, []);
  bedRooms.get(rid).push(b);
}

const bedReport = [];
for (const [rid, bedList] of bedRooms) {
  const room = rooms.get(rid);
  const doorSide = getDoorSide(room.position.x, room.position.z, room.width, room.depth);
  const freeSide = OPPOSITE[doorSide];
  // 床头方向：面向背门墙。rotationY=0 → 床头在 +z（south 背门墙）
  const rotY = freeSide === 'south' ? 0 : 180;
  if (freeSide !== 'south' && freeSide !== 'north') {
    throw new Error(`${rid}: 背门墙为 ${freeSide}，当前求解器只支持南北向床位排布`);
  }
  const headRight = rotY === 180; // 旋转 180° 后床头柜换到 -x 侧
  const leftExt = headRight ? BED.rightExt : BED.leftExt;
  const rightExt = headRight ? BED.leftExt : BED.rightExt;

  // 列：2 列贴左右墙，中间留通道
  const clear = wallClear(room);
  const nCols = Math.min(2, bedList.length);
  const xs = [];
  if (nCols === 1) xs.push(0);
  else {
    xs.push(-room.width / 2 + clear + leftExt);
    xs.push(room.width / 2 - clear - rightExt);
  }
  const colGap = nCols === 2 ? (xs[1] - leftExt) - (xs[0] + rightExt) : Infinity;
  if (nCols === 2 && colGap < BED_GAP - 1e-6) {
    throw new Error(`${rid}: 两列床位净距 ${colGap.toFixed(2)}m < ${BED_GAP}m，房间宽度不足`);
  }

  // 排：从背门墙向内，排距 = 床长 + 通道
  const nRows = Math.ceil(bedList.length / nCols);
  const sign = freeSide === 'south' ? 1 : -1;
  const z0 = sign * (room.depth / 2 - wallClear(room) - BED.len / 2);
  const zs = [];
  for (let r = 0; r < nRows; r++) zs.push(+(z0 - sign * r * (BED.len + ROW_AISLE)).toFixed(3));

  // 门口净空：门扇开启区（深 0.9m）不得与床位重叠
  const doorWallZ = sign === 1 ? room.depth / 2 : -room.depth / 2; // 床所在背门墙
  const doorZ = -doorWallZ;                                        // 门所在墙（局部）
  const bedNorthEdge = sign === 1 ? Math.min(...zs) - BED.len / 2 : Math.max(...zs) + BED.len / 2;
  const doorClear = Math.abs(doorZ - bedNorthEdge) - DOOR_LEAF;
  if (doorClear < -1e-6) {
    throw new Error(`${rid}: 床体侵入门扇开启区 ${(doorClear).toFixed(2)}m`);
  }

  let k = 0;
  for (let r = 0; r < nRows; r++) {
    for (let c = 0; c < nCols && k < bedList.length; c++, k++) {
      const bed = bedList[k];
      const prev = { x: bed.position.x, z: bed.position.z };
      bed.position.x = +xs[c].toFixed(3);
      bed.position.z = zs[r];
      bed.rotation = { ...(bed.rotation || {}), x: 0, y: rotY, z: 0 };
      bedReport.push({
        id: bed.id.replace(/^Bed_/, ''), roomId: rid, doorSide, freeSide,
        from: { x: prev.x, z: prev.z }, to: { x: bed.position.x, z: bed.position.z },
        rotationY: rotY,
        spans: {
          x: [+(bed.position.x - leftExt).toFixed(3), +(bed.position.x + rightExt).toFixed(3)],
          z: [+(bed.position.z - BED.len / 2).toFixed(3), +(bed.position.z + BED.len / 2).toFixed(3)],
        },
      });
    }
  }
}

// ---------- 设备 ----------
// 每台设备相对根节点的实际包围盒（与 Blender 设备模型逐件量取一致），朝向 0（长边沿 z）
const EQUIP_DEF = [
  { key: 'CT',  gltfName: 'EQUIP-CT-001',  roomId: 'f1-r37', bboxX: [-1.00, 1.00], bboxZ: [-0.775, 0.75], basis: '扫描架+检查床整体靠背门墙，前方留 4m 通行与准备区' },
  { key: 'MRI', gltfName: 'EQUIP-MRI-001', roomId: 'f1-r38', bboxX: [-1.10, 1.10], bboxZ: [-0.90, 0.90], basis: '磁体+检查床靠背门墙，屏蔽门外留通行区' },
  { key: 'DR',  gltfName: 'EQUIP-DR-001',  roomId: 'f1-r36', bboxX: [-0.60, 1.05], bboxZ: [-1.20, 1.00], basis: '机架与摄影床靠背门墙，球管侧留操作位' },
  { key: 'LIS', gltfName: 'EQUIP-LIS-001', roomId: 'f1-r42', bboxX: [-1.60, 1.60], bboxZ: [-0.50, 0.50], basis: '3.2m 检验流水线靠背门墙布置，保留下方采血通行' },
];

const equipReport = [];
for (const e of EQUIP_DEF) {
  const room = rooms.get(e.roomId);
  if (!room) throw new Error(`设备 ${e.key} 指向不存在的房间 ${e.roomId}`);
  const doorSide = getDoorSide(room.position.x, room.position.z, room.width, room.depth);
  const freeSide = OPPOSITE[doorSide];
  const sign = freeSide === 'south' ? 1 : -1;   // 背门墙方向
  // 让靠墙侧包围盒边缘距墙内表面正好 WALL_GAP，再反推设备根节点位置
  const limit = room.depth / 2 - wallClear(room);
  const posZ = sign === 1 ? limit - e.bboxZ[1] : -limit - e.bboxZ[0];
  const posX = 0;
  const bbox = {
    x: [+(posX + e.bboxX[0]).toFixed(3), +(posX + e.bboxX[1]).toFixed(3)],
    z: [+(posZ + e.bboxZ[0]).toFixed(3), +(posZ + e.bboxZ[1]).toFixed(3)],
  };
  // 校验：房间内 + 不压门扇开启区
  if (bbox.x[0] < -room.width / 2 + 0.05 || bbox.x[1] > room.width / 2 - 0.05) {
    throw new Error(`${e.key}: x 方向超出房间 (${bbox.x})`);
  }
  const doorZ = -sign * (room.depth / 2);       // 门所在墙（与背门墙相反）
  const nearDoor = Math.min(Math.abs(bbox.z[0] - doorZ), Math.abs(bbox.z[1] - doorZ));
  if (nearDoor < DOOR_LEAF - 1e-6) {
    throw new Error(`${e.key}: 设备侵入门扇开启区（距门墙 ${nearDoor.toFixed(2)}m）`);
  }
  equipReport.push({
    key: e.key, gltfName: e.gltfName, roomId: e.roomId,
    position: { x: +(room.position.x + posX).toFixed(3), y: 0, z: +(room.position.z + posZ).toFixed(3) },
    local: { x: +posX.toFixed(3), z: +posZ.toFixed(3) },
    rotationY: 0, bbox, doorSide, freeSide, doorClearance: +nearDoor.toFixed(3),
    placementSource: 'derived-for-visualization', basis: e.basis,
  });
}

// ---------- 落盘 ----------
fs.writeFileSync(FLOOR_JSON, JSON.stringify(floor, null, 2) + '\n');
const out = {
  version: '1.0-phase4.1',
  generatedBy: 'spatial/tools/fit-floor-placement.mjs',
  note: '本文件为三维展示用的推导位置，不是医院真实安装坐标。floor.json 是床位坐标真源；设备坐标无真源，全部为 derived-for-visualization。',
  constraints: {
    bedSize: { length: BED.len, width: BED.wid },
    wallClearance: WALL_GAP, bedGap: BED_GAP, rowAisle: ROW_AISLE, doorLeaf: DOOR_LEAF,
  },
  equipment: equipReport,
  beds: bedReport,
};
fs.writeFileSync(OUT_JSON, JSON.stringify(out, null, 2) + '\n');

console.log(`[beds] ${bedReport.length} 张床已按房间/门朝向重算，写入 floor.json`);
for (const b of bedReport) {
  console.log(`  ${b.id} (${b.roomId}) 门=${b.doorSide} 床心 (${b.from.x},${b.from.z}) → (${b.to.x},${b.to.z}) 旋转 ${b.rotationY}°`);
}
console.log(`[equip] ${equipReport.length} 台设备靠墙布置，写入 derived-placement.json`);
for (const e of equipReport) {
  console.log(`  ${e.gltfName} (${e.roomId}) 世界 (${e.position.x}, ${e.position.z}) 门侧=${e.doorSide} 门净距=${e.doorClearance}m`);
}
