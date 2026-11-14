#!/usr/bin/env node
/**
 * 阶段 5.2：设备跨系统身份绑定轻量校验。
 *
 * 校验范围（仅证明映射规则与模型/空间映射的一致性，不代表浏览器交互通过）：
 *   1. equipmentBindings.json 内部 ID 唯一性（objectId / gltfName / businessEquipmentId）。
 *   2. 绑定条目与 space-objects.json 的设备条目一一对应（objectId / gltfName / businessId / roomId）。
 *   3. 绑定条目与 GLB 实际节点一一对应（根节点 extras.objectId + 组件 displayName=gltfName）。
 *   4. GLB 中的设备 objectId 全部被绑定覆盖，无遗漏、无多余。
 *   5. （可选）连接本机后端，确认 businessEquipmentId 出现在 /api/twin/equipment 的真实返回中。
 *
 * 用法：
 *   node spatial/tools/verify-equipment-binding.mjs
 *   node spatial/tools/verify-equipment-binding.mjs --api=http://localhost:8080
 *   登录账号默认取演示账号 admin/123456（与登录页一致），可用 TWIN_USER/TWIN_PASS 覆盖。
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '../..');
const readJson = (rel) => JSON.parse(fs.readFileSync(path.join(ROOT, rel), 'utf8'));

const errors = [];
const info = [];
const check = (cond, message) => { if (!cond) errors.push(message); };

// ---------- 1. 绑定表唯一性 ----------
const bindingFile = readJson('frontend/src/pages/DigitalTwin/data/equipmentBindings.json');
const bindings = bindingFile.bindings ?? [];
check(bindings.length === 4, `绑定条目数=${bindings.length}，预期 4 台设备`);

const unique = (key) => {
  const seen = new Set();
  for (const b of bindings) {
    const v = b[key];
    if (v === null || v === undefined) continue;
    check(!seen.has(v), `${key} 重复：${v}`);
    seen.add(v);
  }
  return seen;
};
const objectIds = unique('objectId');
const gltfNames = unique('gltfName');
const businessIds = unique('businessEquipmentId');

for (const b of bindings) {
  check(typeof b.businessEquipmentId === 'string' && b.businessEquipmentId.length > 0,
    `${b.gltfName} 缺少 businessEquipmentId（如确有设备未接入后端，应显式写 null 并标注未关联）`);
}

// ---------- 2. 与 space-objects.json 对齐 ----------
const spaceObjects = readJson('spatial/mapping/space-objects.json');
const spatialEquip = (spaceObjects.objects ?? []).filter((o) => o.objectType === 'equipment');
check(spatialEquip.length === bindings.length,
  `space-objects.json 设备条目=${spatialEquip.length}，绑定条目=${bindings.length}`);

for (const b of bindings) {
  const spatial = spatialEquip.find((o) => o.objectId === b.objectId);
  if (!spatial) { errors.push(`space-objects.json 缺少 objectId=${b.objectId}`); continue; }
  check(spatial.gltfName === b.gltfName, `${b.objectId} gltfName 不一致：space=${spatial.gltfName} binding=${b.gltfName}`);
  check(spatial.businessId === b.spatialBusinessId, `${b.objectId} businessId 不一致：space=${spatial.businessId} binding=${b.spatialBusinessId}`);
  check(spatial.roomId === b.roomId, `${b.objectId} roomId 不一致：space=${spatial.roomId} binding=${b.roomId}`);
  check(spatial.placementSource === 'derived-for-visualization',
    `${b.objectId} placementSource=${spatial.placementSource}，面板文案需与实际一致`);
}
for (const s of spatialEquip) {
  check(objectIds.has(s.objectId), `space-objects.json 的设备 ${s.objectId} 未登记到 equipmentBindings.json`);
}

// ---------- 3. GLB 实际节点 ----------
const glb = fs.readFileSync(path.join(ROOT, 'spatial/models/clinical-floor-1f/clinical-floor-1f.glb'));
check(glb.readUInt32LE(0) === 0x46546c67, 'GLB magic 校验失败');
const jsonLen = glb.readUInt32LE(12);
const gltf = JSON.parse(glb.slice(20, 20 + jsonLen).toString('utf8'));
const nodes = (gltf.nodes ?? []).map((n, i) => ({ i, name: n.name, extras: n.extras ?? {} }));
const glbEquipNodes = nodes.filter((n) => n.extras.objectType === 'equipment');
const glbEquipRoots = glbEquipNodes.filter((n) => !n.extras.geometryRole);
const glbEquipComponents = glbEquipNodes.filter((n) => n.extras.geometryRole === 'equipment_component');
const glbObjectIds = new Set(glbEquipRoots.map((n) => n.extras.objectId));

check(glbObjectIds.size === bindings.length,
  `GLB 设备根节点=${glbObjectIds.size}，绑定条目=${bindings.length}`);
for (const b of bindings) {
  const root = glbEquipRoots.find((n) => n.extras.objectId === b.objectId);
  check(!!root, `GLB 缺少设备根节点 objectId=${b.objectId}`);
  if (root) {
    check(root.extras.displayName === b.equipmentType,
      `${b.objectId} 根节点 displayName=${root.extras.displayName}，预期经济类型=${b.equipmentType}`);
    // GLB 根节点 businessId 与 space-objects.json 存在历史命名差异（如 LIS / 检验），
    // 身份匹配不使用该字段，仅记录差异，不修改 GLB。
    if (root.extras.businessId !== b.spatialBusinessId) {
      info.push(`${b.objectId}：GLB 根节点 businessId=${root.extras.businessId}，space-objects.json businessId=${b.spatialBusinessId}（身份以 objectId 为准）`);
    }
    check(root.extras.roomId === b.roomId, `${b.objectId} 根节点 roomId=${root.extras.roomId}，预期=${b.roomId}`);
  }
  const components = glbEquipComponents.filter((n) => n.extras.objectId === b.objectId);
  check(components.length > 0, `${b.objectId} 缺少可拾取的组件节点（geometryRole=equipment_component）`);
  for (const c of components) {
    check(c.extras.targetObjectId === b.objectId, `${c.name} targetObjectId=${c.extras.targetObjectId}，预期=${b.objectId}`);
    check(c.extras.displayName === b.gltfName, `${c.name} displayName=${c.extras.displayName}，预期=${b.gltfName}`);
    check(c.extras.pickable === true, `${c.name} pickable 不为 true`);
  }
}
for (const id of glbObjectIds) {
  check(objectIds.has(id), `GLB 设备 ${id} 未登记到 equipmentBindings.json（会出现“空间映射未配置”）`);
}
info.push(`GLB 设备：根节点 ${glbEquipRoots.length} 个，可拾取组件 ${glbEquipComponents.length} 个`);

// ---------- 4. 可选：连接真实后端 ----------
const apiArg = process.argv.find((a) => a.startsWith('--api='));
const apiBase = apiArg ? apiArg.slice('--api='.length) : process.env.TWIN_API_BASE;
if (!apiBase) {
  info.push('未提供 --api，跳过后端 /twin/equipment 真实数据校验');
} else {
  const username = process.env.TWIN_USER ?? 'admin';
  const password = process.env.TWIN_PASS ?? '123456';
  try {
    const loginRes = await fetch(`${apiBase}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    });
    const loginBody = await loginRes.json();
    check(loginRes.ok && loginBody.code === 0, `登录失败：HTTP ${loginRes.status} code=${loginBody.code}`);
    const token = loginBody?.data?.token;
    check(typeof token === 'string' && token.length > 0, '登录响应缺少 token');

    const eqRes = await fetch(`${apiBase}/api/twin/equipment`, { headers: { 'X-Auth-Token': token } });
    const eqBody = await eqRes.json();
    check(eqRes.ok && eqBody.code === 0, `/api/twin/equipment 失败：HTTP ${eqRes.status} code=${eqBody.code}`);
    const devices = eqBody?.data ?? [];
    const byId = new Map(devices.map((d) => [d.id, d]));

    for (const b of bindings) {
      if (!b.businessEquipmentId) {
        info.push(`${b.gltfName}：未登记业务 ID → 面板应显示“业务数据未关联”`);
        continue;
      }
      const d = byId.get(b.businessEquipmentId);
      check(!!d, `后端 /api/twin/equipment 未返回 ${b.businessEquipmentId}（${b.gltfName}）`);
      if (d) {
        info.push(`${b.objectId} → ${d.id} | ${d.name} | status=${d.status}(${d.statusLabel}) | today=${d.todayCount} | queue=${d.queueCount}`);
      }
    }

    const mapped = new Set(bindings.map((b) => b.businessEquipmentId).filter(Boolean));
    const unmapped = devices.filter((d) => !mapped.has(d.id));
    if (unmapped.length) {
      info.push(`后端存在 ${unmapped.length} 条未对应 1F 三维对象的设备记录：${unmapped.map((d) => `${d.id}(${d.name})`).join('、')}`);
    }
  } catch (e) {
    errors.push(`后端校验异常：${e instanceof Error ? e.message : String(e)}`);
  }
}

// ---------- 5. 输出 ----------
console.log('=== 设备身份绑定校验 ===');
for (const b of bindings) {
  console.log(`  ${b.objectId.padEnd(14)} ${b.gltfName.padEnd(16)} ${String(b.businessEquipmentId).padEnd(8)} room=${b.roomId}  ${b.displayName}`);
}
for (const line of info) console.log(`  · ${line}`);
if (errors.length) {
  console.error(`\nFAIL：发现 ${errors.length} 个问题`);
  for (const e of errors) console.error(`  - ${e}`);
  process.exit(1);
}
console.log('\nPASS：设备绑定、空间映射与 GLB 节点一致');
