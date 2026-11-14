/**
 * 阶段 4.1 验收：房间拾取元数据（几何级）
 * 直接解析 clinical-floor-1f.glb 的 JSON 块，逐房间检查可拾取 Mesh（而不是空根节点）
 * 是否携带 objectId / objectType / roomId / floorId / displayName / pickable / targetObjectId。
 * 用法：node spatial/models/clinical-floor-1f/verify-room-picking-metadata.js
 */
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "../../..");
const GLB = path.join(ROOT, "spatial/models/clinical-floor-1f/clinical-floor-1f.glb");
if (!fs.existsSync(GLB)) { console.error("GLB not found:", GLB); process.exit(2); }

const buf = fs.readFileSync(GLB);
if (buf.length < 20 || buf.readUInt32LE(0) !== 0x46546c67) { console.error("invalid GLB magic"); process.exit(2); }
const json = JSON.parse(buf.slice(20, 20 + buf.readUInt32LE(12)).toString("utf8"));
const nodes = json.nodes || [];

const parent = new Map();
nodes.forEach((n, i) => (n.children || []).forEach((c) => parent.set(c, i)));
const subtree = (i) => [i, ...((nodes[i].children || []).flatMap(subtree))];

const REQUIRED = ["objectId", "objectType", "roomId", "floorId", "displayName", "pickable", "targetObjectId"];
const PROBLEMS = [];
let pickableTotal = 0;

const rooms = nodes
  .map((n, i) => ({ n, i }))
  .filter(({ n }) => /^ROOM-F1-R\d+$/.test(n.name || ""));

console.log("=".repeat(72));
console.log(" 房间拾取元数据验收（阶段 4.1，几何级）");
console.log("=".repeat(72));
console.log(`房间根节点：${rooms.length}（期望 68）`);
if (rooms.length !== 68) PROBLEMS.push(`房间根节点 ${rooms.length} != 68`);

const rows = [];
for (const { n, i } of rooms) {
  const roomId = (n.extras || {}).roomId || n.name.replace(/^ROOM-/i, "").toLowerCase();
  const meshes = subtree(i).filter((j) => nodes[j].mesh !== undefined);
  const pickables = meshes.filter((j) => nodes[j].extras && nodes[j].extras.pickable === true);
  pickableTotal += pickables.length;
  const roles = new Set(pickables.map((j) => nodes[j].extras.geometryRole));
  const bad = [];
  for (const j of pickables) {
    const ex = nodes[j].extras;
    for (const k of REQUIRED) {
      if (ex[k] === undefined || ex[k] === null || ex[k] === "") bad.push(`${nodes[j].name}:${k}`);
    }
    if (ex.objectType !== "room") bad.push(`${nodes[j].name}:objectType=${ex.objectType}`);
    if (ex.roomId !== roomId) bad.push(`${nodes[j].name}:roomId=${ex.roomId}!=${roomId}`);
    if (ex.targetObjectId !== n.extras.objectId) bad.push(`${nodes[j].name}:targetObjectId mismatch`);
  }
  const isCorridor = /走廊/.test(n.extras.displayName || "");
  const need = isCorridor ? ["wall", "floor"] : ["wall", "floor", "door"];
  const missingRoles = need.filter((r) => !roles.has(r));
  const ok = pickables.length > 0 && missingRoles.length === 0 && bad.length === 0;
  if (!ok) PROBLEMS.push(`${n.name} pickable=${pickables.length} roles=[${[...roles]}] missing=${missingRoles} badKeys=${bad.slice(0, 6)}`);
  rows.push({ room: n.name, roomId, meshes: meshes.length, pickables: pickables.length,
              roles: [...roles].sort().join("+"), ok });
}

for (const r of rows) {
  console.log(`${r.ok ? "PASS" : "FAIL"}  ${r.room.padEnd(13)} meshes=${String(r.meshes).padStart(2)} ` +
              `pickable=${String(r.pickables).padStart(2)}  roles=${r.roles}`);
}

const sem = nodes.filter((n) => n.extras && n.extras.sceneId === "clinical-floor-1f");
const nullPhys = sem.filter((n) => n.extras.physicalBuildingId === null).length;
const nonNull = sem.filter((n) => n.extras.physicalBuildingId !== null).length;

console.log("\n--- 场景语义 ---");
console.log(`sceneId 节点数         : ${sem.length}（房间 68 + 床 24 + 设备 4 + 楼层根 1 = 97）`);
console.log(`physicalBuildingId null: ${nullPhys}  非 null: ${nonNull}`);
if (sem.length !== 97) PROBLEMS.push(`sceneId 节点数 ${sem.length} != 97`);
if (nonNull !== 0) PROBLEMS.push(`${nonNull} 个节点 physicalBuildingId 非 null`);
if (sem.some((n) => n.extras.navigationEntryBuildingId !== "b-outpatient")) {
  PROBLEMS.push("navigationEntryBuildingId 不统一为 b-outpatient");
}

console.log("\n--- 汇总 ---");
console.log(`可拾取几何节点总数：${pickableTotal}`);
console.log(`问题数：${PROBLEMS.length}`);
PROBLEMS.forEach((p) => console.log("  - " + p));
console.log(PROBLEMS.length === 0 ? "RESULT: PASS" : "RESULT: FAIL");
process.exit(PROBLEMS.length === 0 ? 0 : 1);
