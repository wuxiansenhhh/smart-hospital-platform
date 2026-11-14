/**
 * 阶段 4.1 验收：24 张床位穿墙 / 门洞 / 相互碰撞 逐床检查
 * 真源：spatial/floors/demo-1f/floor.json（床位局部坐标）+ spatial/mapping/derived-placement.json（求解记录）
 * 独立重算旋转后包围盒（床长 2.1m 不缩短），按墙体内表面计算净距。
 * 用法：node spatial/models/clinical-floor-1f/verify-bed-clearance.js
 */
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "../../..");
const read = (p) => JSON.parse(fs.readFileSync(path.join(ROOT, p), "utf8"));
const floor = read("spatial/floors/demo-1f/floor.json");
const derived = read("spatial/mapping/derived-placement.json");

// 与 Blender build_bed 一致的床体占地（含床头柜/监护仪/输液架）
const BED = { len: 2.1, leftExt: 0.57, rightExt: 1.04, wid: 1.0 };
const DOOR_LEAF = 0.9;
const DOOR_DEPTH = 0.9;
const WALL_GAP_MIN = 0.10, WALL_GAP_MAX = 0.15;
const BED_GAP_MIN = 0.30;

const roomMap = new Map(floor.rooms.map((r) => [r.id.replace(/^Room_/, ""), r]));
const dvMap = new Map(derived.beds.map((b) => [b.id, b]));
const problems = [];

const wallThickness = (room) => room.wallThickness ?? 0.12;
const innerRect = (room) => {
  const wt = wallThickness(room);
  return {
    x0: room.position.x - room.width / 2 + wt / 2,
    x1: room.position.x + room.width / 2 - wt / 2,
    z0: room.position.z - room.depth / 2 + wt / 2,
    z1: room.position.z + room.depth / 2 - wt / 2,
  };
};

const doorRect = (room, side) => {
  const cx = room.position.x, cz = room.position.z;
  const w = room.width, d = room.depth;
  const half = DOOR_LEAF / 2;
  if (side === "south") return { x0: cx - half, x1: cx + half, z0: cz + d / 2 - DOOR_DEPTH, z1: cz + d / 2 };
  if (side === "north") return { x0: cx - half, x1: cx + half, z0: cz - d / 2, z1: cz - d / 2 + DOOR_DEPTH };
  if (side === "east")  return { x0: cx + w / 2 - DOOR_DEPTH, x1: cx + w / 2, z0: cz - half, z1: cz + half };
  return { x0: cx - w / 2, x1: cx - w / 2 + DOOR_DEPTH, z0: cz - half, z1: cz + half };
};

const overlap = (a, b) => !(a.x1 <= b.x0 || b.x1 <= a.x0 || a.z1 <= b.z0 || b.z1 <= a.z0);
const gapBetween = (a, b) => Math.max(
  Math.max(b.x0 - a.x1, a.x0 - b.x1),
  Math.max(b.z0 - a.z1, a.z0 - b.z1),
);

// 床长必须保持 2.1m，禁止缩短
if (derived.constraints?.bedSize?.length !== 2.1) {
  problems.push(`床长被改动：${derived.constraints?.bedSize?.length}（要求 2.1m，禁止缩短到 1.6m）`);
}

console.log("=".repeat(120));
console.log(" 床位净距验收（阶段 4.1）—— 床长 2.1m 保持不变，按墙体内表面计算");
console.log("=".repeat(120));

const rectsByRoom = new Map();
const rows = [];
for (const bed of floor.beds) {
  const id = bed.id.replace(/^Bed_/, "");
  const roomId = bed.roomId.replace(/^Room_/, "");
  const room = roomMap.get(roomId);
  const dv = dvMap.get(id);
  if (!room) { problems.push(`${id} 引用未知房间 ${roomId}`); continue; }
  if (!dv) { problems.push(`${id} 缺少 derived-placement 记录`); continue; }

  const cx = room.position.x + bed.position.x;
  const cz = room.position.z + bed.position.z;
  const rot = ((bed.rotation?.y ?? 0) % 360 + 360) % 360;
  const left = rot === 180 ? BED.rightExt : BED.leftExt;
  const right = rot === 180 ? BED.leftExt : BED.rightExt;
  const rect = { x0: +(cx - left).toFixed(3), x1: +(cx + right).toFixed(3),
                 z0: +(cz - BED.len / 2).toFixed(3), z1: +(cz + BED.len / 2).toFixed(3) };
  rectsByRoom.set(roomId, [...(rectsByRoom.get(roomId) || []), { id, rect }]);

  const inner = innerRect(room);
  const gaps = {
    west: +(rect.x0 - inner.x0).toFixed(3),
    east: +(inner.x1 - rect.x1).toFixed(3),
    north: +(rect.z0 - inner.z0).toFixed(3),
    south: +(inner.z1 - rect.z1).toFixed(3),
  };
  const minGap = Math.min(...Object.values(gaps));

  // 位置未被改写（floor.json 真源 = 求解结果）
  const toMatch = Math.abs(dv.to.x - bed.position.x) < 0.002 && Math.abs(dv.to.z - bed.position.z) < 0.002;
  if (!toMatch) problems.push(`${id} floor.json position 与求解结果不一致`);

  if (minGap < WALL_GAP_MIN - 0.002) problems.push(`${id} 最小墙净距 ${minGap.toFixed(3)}m < ${WALL_GAP_MIN}m（穿墙或过近）`);
  if (minGap > WALL_GAP_MAX + 0.25) problems.push(`${id} 未贴墙（最小净距 ${minGap.toFixed(3)}m），空间利用不足`);
  if (Object.values(gaps).some((g) => g < -0.002)) problems.push(`${id} 包围盒越出房间边界 ${JSON.stringify(gaps)}`);

  const dz = doorRect(room, dv.doorSide);
  const blocksDoor = overlap(rect, dz);
  if (blocksDoor) problems.push(`${id} 占用 ${dv.doorSide} 门扇开启区`);

  rows.push({
    id, roomId, rot, size: `${BED.len.toFixed(2)}×${(left + right).toFixed(2)}`,
    orig: `(${dv.from.x}, ${dv.from.z})`, adj: `(${bed.position.x}, ${bed.position.z})`,
    world: `(${cx.toFixed(2)}, ${cz.toFixed(2)})`,
    rect: `[${rect.x0}, ${rect.x1}] × [${rect.z0}, ${rect.z1}]`,
    gaps, minGap, door: `${dv.doorSide}${blocksDoor ? "/BLOCKED" : "/clear"}`,
  });
}

for (const [roomId, arr] of rectsByRoom) {
  for (let i = 0; i < arr.length; i++) {
    for (let j = i + 1; j < arr.length; j++) {
      const gap = +gapBetween(arr[i].rect, arr[j].rect).toFixed(3);
      const row = rows.find((r) => r.id === arr[i].id);
      row.collision = (row.collision || []).concat(`${arr[j].id}:${gap}m`);
      if (gap < 0) problems.push(`${roomId} ${arr[i].id} / ${arr[j].id} 相互穿插 ${gap}m`);
      else if (gap < BED_GAP_MIN - 0.002) problems.push(`${roomId} ${arr[i].id} / ${arr[j].id} 净距 ${gap}m < ${BED_GAP_MIN}m`);
    }
  }
}

for (const r of rows) {
  const g = r.gaps;
  console.log(`${r.id}  ${r.roomId}  rot=${String(r.rot).padStart(3)}  size=${r.size}  ` +
              `orig=${r.orig} -> adj=${r.adj}  world=${r.world}`);
  console.log(`    rect=${r.rect}  W/E/N/S=${g.west}/${g.east}/${g.north}/${g.south}  min=${r.minGap.toFixed(3)}  ` +
              `door=${r.door}  pairs=${(r.collision || ["none"]).join(", ")}`);
}

const mins = rows.map((r) => r.minGap);
console.log("\n--- 汇总 ---");
console.log(`床位数量            : ${rows.length}（期望 24）`);
console.log(`最小墙净距          : ${Math.min(...mins).toFixed(3)}m / 最大 ${Math.max(...mins).toFixed(3)}m`);
console.log(`床长                : ${BED.len.toFixed(2)}m（未缩短）`);
console.log(`问题数              : ${problems.length}`);
problems.forEach((p) => console.log("  - " + p));
if (rows.length !== 24) problems.push(`床位数量 ${rows.length} != 24`);
console.log(problems.length === 0 ? "RESULT: PASS" : "RESULT: FAIL");
process.exit(problems.length === 0 ? 0 : 1);
