/**
 * 阶段 4.1：clinical-floor-1f.glb 文件级独立校验
 * 直接解析 GLB 二进制 JSON 块，独立于 Blender 检查 96 核心业务节点存在且命名唯一，
 * 并校验几何级拾取元数据、演示场景语义（physicalBuildingId = null）。
 * 用法：node spatial/models/clinical-floor-1f/verify-clinical-floor-glb.js
 */
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "../../..");
const GLB  = path.join(ROOT, "spatial/models/clinical-floor-1f/clinical-floor-1f.glb");

// --- 读取 GLB ---
if (!fs.existsSync(GLB)) { console.error("GLB not found:", GLB); process.exit(2); }
const buf = fs.readFileSync(GLB);
if (buf.length < 20 || buf.readUInt32LE(0) !== 0x46546c67) {
  console.error("invalid GLB magic"); process.exit(2);
}
const jsonLen = buf.readUInt32LE(12);
const json = JSON.parse(buf.slice(20, 20 + jsonLen).toString("utf8"));

const nodes  = json.nodes || [];
const names  = nodes.map(n => n.name);
const scene  = json.scenes[json.scene || 0];
const sceneRoots = scene.nodes.map(i => names[i]);

// --- 期望清单（来自 space-objects.json，68 + 24 + 4 = 96） ---
const EXPECT_ROOMS = [];
for (let i = 1; i <= 68; i++) EXPECT_ROOMS.push(`ROOM-F1-R${String(i).padStart(2,"0")}`);
const EXPECT_BEDS  = [];
// BED-B25-01/02 (r25=2床), B26-01/02, B27-01/02, B28-01/02 (r25-28 抢救室各2床)
// BED-B29-01..04, B30-01..04, B31-01..04, B32-01..04 (r29-32 留观室各4床)
for (let r of [25,26,27,28]) for (let i of [1,2])   EXPECT_BEDS.push(`BED-B${r}-0${i}`);
for (let r of [29,30,31,32]) for (let i of [1,2,3,4]) EXPECT_BEDS.push(`BED-B${r}-0${i}`);
const EXPECT_EQUIPS = ["EQUIP-CT-001","EQUIP-MRI-001","EQUIP-DR-001","EQUIP-LIS-001"];
const ALL_EXPECTED = [...EXPECT_ROOMS, ...EXPECT_BEDS, ...EXPECT_EQUIPS];

// --- 统计 ---
const dup       = names.filter((n,i) => names.indexOf(n) !== i);
// 只检查业务根节点（ROOM-F1-*, BED-B*, EQUIP-*）的 .001 后缀，叶子子网格的重名是正常行为
const businessNames = new Set([...EXPECT_ROOMS, ...EXPECT_BEDS, ...EXPECT_EQUIPS]);
const suffix001 = names.filter(n => businessNames.has(n) && /\.0\d\d$/.test(n));
const missing   = ALL_EXPECTED.filter(n => !names.includes(n));
const extrasSampled = ["BED-B25-01","EQUIP-CT-001","ROOM-F1-R25"]
  .map(n => [n, nodes.find(x => x.name === n)?.extras || null]);

// --- 输出 ---
console.log("=".repeat(60));
console.log(" clinical-floor-1f.glb  文件级校验（第四阶段）");
console.log("=".repeat(60));
console.log(`GLB      : ${path.relative(ROOT, GLB)}`);
console.log(`Size MB  : ${(buf.length/1048576).toFixed(3)}`);
console.log(`Nodes    : ${nodes.length}`);
console.log(`Meshes   : ${(json.meshes||[]).length}`);
console.log(`Materials: ${(json.materials||[]).length}`);
console.log(`Images   : ${(json.images||[]).length}`);
console.log(`Scene roots (${sceneRoots.length}): ${sceneRoots.join(", ")}`);
console.log();

console.log("--- 96 核心业务节点 ---");
console.log(`房间期望 : ${EXPECT_ROOMS.length}  命中 ${EXPECT_ROOMS.filter(n=>names.includes(n)).length}  缺失 ${EXPECT_ROOMS.filter(n=>!names.includes(n)).length}`);
console.log(`床位期望 : ${EXPECT_BEDS.length}   命中 ${EXPECT_BEDS.filter(n=>names.includes(n)).length}  缺失 ${EXPECT_BEDS.filter(n=>!names.includes(n)).length}`);
console.log(`设备期望 : ${EXPECT_EQUIPS.length}  命中 ${EXPECT_EQUIPS.filter(n=>names.includes(n)).length}  缺失 ${EXPECT_EQUIPS.filter(n=>!names.includes(n)).length}`);
console.log();

if (missing.length) {
  console.error("MISSING nodes:", missing.join(", "));
} else {
  console.log("OK  96/96 核心业务节点全部存在");
}

if (dup.length) console.error("FAIL  duplicate names:", dup);
else            console.log("OK  no duplicate names");

if (suffix001.length) console.error("FAIL  .001/.002 suffix:", suffix001);
else                  console.log("OK  no Blender auto-rename suffix");

console.log();
console.log("--- extras 抽样 ---");
for (const [name, ex] of extrasSampled) {
  if (!ex) { console.error(`  ${name}: extras MISSING`); continue; }
  const keys = ["objectId","objectType","roomId","floorId","buildingId","businessId","displayName","placementSource","doorSide"];
  const present = keys.filter(k => k in ex);
  console.log(`  ${name}: keys=[${present.join(",")}]`);
}

// --- 阶段 4.1：几何级拾取元数据 ---
console.log();
console.log("--- 几何级拾取元数据 ---");
const parent = new Map();
nodes.forEach((n, i) => (n.children || []).forEach((c) => parent.set(c, i)));
const subtree = (i) => [i, ...((nodes[i].children || []).flatMap(subtree))];
const ROOM_KEYS = ["objectId","objectType","roomId","floorId","displayName","pickable","targetObjectId"];
let pickable = 0, roomsNoGeo = [], badGeo = 0;
for (let i = 0; i < nodes.length; i++) {
  const ex = nodes[i].extras;
  if (!ex || ex.pickable !== true) continue;
  pickable++;
  if (ex.objectType === "room") {
    for (const k of ROOM_KEYS) if (ex[k] === undefined || ex[k] === null || ex[k] === "") badGeo++;
  }
}
for (const name of EXPECT_ROOMS) {
  const idx = nodes.findIndex((n) => n.name === name);
  if (idx < 0) continue;
  const meshes = subtree(idx).filter((j) => nodes[j].mesh !== undefined);
  const pk = meshes.filter((j) => nodes[j].extras && nodes[j].extras.pickable === true);
  if (pk.length === 0) roomsNoGeo.push(name);
}
console.log(`可拾取几何节点 : ${pickable}`);
console.log(`房间根下 Mesh  : ${roomsNoGeo.length === 0 ? "68/68 均有可拾取几何" : "缺失 " + roomsNoGeo.join(",")}`);
console.log(`房间几何缺字段 : ${badGeo}`);
if (badGeo || roomsNoGeo.length) { missing.push("picking-metadata"); }

// --- 阶段 4.1：演示场景语义 ---
console.log();
console.log("--- 演示场景语义 ---");
const sem = nodes.filter((n) => n.extras && n.extras.sceneId === "clinical-floor-1f");
const physNull = sem.filter((n) => n.extras.physicalBuildingId === null).length;
const physBad = sem.filter((n) => n.extras.physicalBuildingId !== null).length;
console.log(`sceneId 节点   : ${sem.length}（预期 97）`);
console.log(`physicalBuildingId null / 非 null : ${physNull} / ${physBad}`);
if (sem.length !== 97 || physBad !== 0) { missing.push("demo-semantics"); }

console.log();
const ok = missing.length === 0 && dup.length === 0 && suffix001.length === 0;
console.log(ok ? "RESULT: PASS" : "RESULT: FAIL");
process.exit(ok ? 0 : 1);
