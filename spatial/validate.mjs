// Hospital Spatial Data 校验脚本（Node 原生，无第三方依赖）
// 运行：node validate.mjs
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const __dirname = dirname(fileURLToPath(import.meta.url));
const SCHEMA_VERSION = '1.0.0';

function loadJson(rel) {
  return JSON.parse(readFileSync(join(__dirname, rel), 'utf-8'));
}

const hospital = loadJson('hospital.json');
const buildings = loadJson('buildings.json');
const floor = loadJson('floors/demo-1f/floor.json');
const zones = loadJson('floors/demo-1f/zones.json');
const bindings = loadJson('floors/demo-1f/bindings.json');
const templates = loadJson('templates/roomTemplates.json');
const assets = loadJson('assets/assets.json');

const errors = [];
const warnings = [];

// 1. schemaVersion 合法
[
  ['hospital.json', hospital],
  ['buildings.json', buildings],
  ['floor.json', floor],
  ['zones.json', zones],
  ['bindings.json', bindings],
  ['roomTemplates.json', templates],
  ['assets.json', assets],
].forEach(([label, obj]) => {
  if (obj.schemaVersion !== SCHEMA_VERSION) {
    errors.push(`${label}: schemaVersion=${obj.schemaVersion}（期望 ${SCHEMA_VERSION}）`);
  }
});

// 索引
const buildingIds = new Set(buildings.buildings.map((b) => b.id));
const floorIds = new Set();
buildings.buildings.forEach((b) => b.floors.forEach((f) => floorIds.add(f.id)));
const roomIds = new Set(floor.rooms.map((r) => r.id));
const bedIds = new Set(floor.beds.map((b) => b.id));

// 2. ID 唯一
const seen = new Map();
function collectId(id, label) {
  if (seen.has(id)) errors.push(`ID 重复: "${id}"（${label} 与 ${seen.get(id)} 冲突）`);
  else seen.set(id, label);
}
buildings.buildings.forEach((b) => collectId(b.id, `building`));
buildings.buildings.forEach((b) => b.floors.forEach((f) => collectId(f.id, `floor`)));
floor.rooms.forEach((r) => collectId(r.id, `room`));
floor.beds.forEach((b) => collectId(b.id, `bed`));
zones.zones.forEach((z) => collectId(z.id, `zone`));
Object.keys(bindings.deviceToEquipment).forEach((d) => collectId(d, `device`));

// 3. Room parent 合法 + 7. 尺寸 + template 存在
const templateTypes = new Set(templates.roomTemplates.map((t) => t.type));
floor.rooms.forEach((r) => {
  if (!buildingIds.has(r.buildingId)) errors.push(`Room ${r.id}: buildingId "${r.buildingId}" 不存在`);
  if (!floorIds.has(r.floorId)) errors.push(`Room ${r.id}: floorId "${r.floorId}" 不存在`);
  if (!(r.width > 0)) errors.push(`Room ${r.id}: width 必须 > 0`);
  if (!(r.depth > 0)) errors.push(`Room ${r.id}: depth 必须 > 0`);
  if (!(r.height > 0)) errors.push(`Room ${r.id}: height 必须 > 0`);
  if (!templateTypes.has(r.template)) warnings.push(`Room ${r.id}: template "${r.template}" 未在 roomTemplates.json 中定义`);
});

// 4. Bed roomId 存在 + 8. Bed 坐标存在
floor.beds.forEach((b) => {
  if (!roomIds.has(b.roomId)) errors.push(`Bed ${b.id}: roomId "${b.roomId}" 不存在`);
  const p = b.position;
  if (typeof p?.x !== 'number' || typeof p?.y !== 'number' || typeof p?.z !== 'number') {
    errors.push(`Bed ${b.id}: 坐标 position 缺失或非数值`);
  }
});

// 5. Device roomId 存在
Object.entries(bindings.deviceToEquipment).forEach(([deviceId, info]) => {
  if (!info.roomId) errors.push(`Device ${deviceId}: 缺少 roomId`);
  else if (!roomIds.has(info.roomId)) errors.push(`Device ${deviceId}: roomId "${info.roomId}" 不存在`);
});

// 6. Zone 引用合法
zones.zones.forEach((z) => {
  z.roomIds.forEach((rid) => {
    if (!roomIds.has(rid)) errors.push(`Zone ${z.id}: roomId "${rid}" 不存在`);
  });
});

// 资产引用检查
const assetIds = new Set(assets.assets.map((a) => a.assetId));
templates.roomTemplates.forEach((t) => {
  (t.furnishing || []).forEach((f) => {
    if (!assetIds.has(f.assetId)) warnings.push(`Template ${t.type}: assetId "${f.assetId}" 未注册`);
  });
  (t.equipment || []).forEach((e) => {
    if (!assetIds.has(e.assetId)) warnings.push(`Template ${t.type}: assetId "${e.assetId}" 未注册`);
  });
});

// 楼层标高公式校验：elevation = (floorNo - 1) * floorHeight
buildings.buildings.forEach((b) => {
  b.floors.forEach((f) => {
    const expected = (f.floorNo - 1) * b.floorHeight;
    if (Math.abs(f.elevation - expected) > 0.001) {
      errors.push(`Floor ${f.id}: elevation=${f.elevation}，应为 (${f.floorNo}-1)*${b.floorHeight}=${expected}`);
    }
  });
});

const counts = {
  buildings: buildingIds.size,
  floors: floorIds.size,
  rooms: roomIds.size,
  beds: bedIds.size,
  zones: zones.zones.length,
  devices: Object.keys(bindings.deviceToEquipment).length,
  templates: templates.roomTemplates.length,
  assets: assets.assets.length,
};

console.log('=== Hospital Spatial Data 校验报告 ===');
console.log(JSON.stringify(counts, null, 2));
console.log(`错误: ${errors.length} 条`);
errors.forEach((e) => console.log('  [ERROR] ' + e));
console.log(`警告: ${warnings.length} 条`);
warnings.forEach((w) => console.log('  [WARN] ' + w));
console.log(`结果: ${errors.length === 0 ? '通过' : '失败'}`);
process.exit(errors.length === 0 ? 0 : 1);
