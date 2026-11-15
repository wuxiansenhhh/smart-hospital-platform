#!/usr/bin/env node
/**
 * 阶段 6.1：急诊留观床位空间 ↔ 业务绑定轻量校验。
 *
 * 校验范围（仅证明映射规则与空间映射/模型的一致性，不代表浏览器交互通过）：
 *   1. bedBindings.json 覆盖 1F 全部 16 张留观床位（f1-r29 ~ f1-r32），且 sceneBedId 唯一。
 *   2. 每条记录的 objectId / gltfName / roomId 与 space-objects.json 的床位条目一致。
 *   3. 每条记录的 gltfName 与 GLB 实际节点一致（根节点 name + 组件 displayName）。
 *   4. BOUND 记录：bedNo 非空、不重复、evidence 非空（禁止序号推算/下标推断）。
 *   5. UNCONFIRMED 记录：bedNo 必须为 null（不得预填推测值）。
 *   6. 抢救室 8 张床位（f1-r25 ~ f1-r28）不得出现在本绑定文件中。
 *   7. （可选）连接本机后端，校验 /api/twin/observation-beds 的数据口径与隐私边界。
 *
 * 用法：
 *   node spatial/tools/verify-bed-binding.mjs
 *   node spatial/tools/verify-bed-binding.mjs --api=http://localhost:8080
 *   登录账号默认取演示账号 admin/123456，可用 TWIN_USER/TWIN_PASS 覆盖。
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '../..');
const readJson = (rel) => JSON.parse(fs.readFileSync(path.join(ROOT, rel), 'utf8'));

const errors = [];
const info = [];
const check = (cond, message) => { if (!cond) errors.push(message); };

const OBSERVATION_ROOM_IDS = new Set(['f1-r29', 'f1-r30', 'f1-r31', 'f1-r32']);
const RESCUE_ROOM_IDS = new Set(['f1-r25', 'f1-r26', 'f1-r27', 'f1-r28']);
const OBSERVATION_BED_COUNT = 16;

// ---------- 1. 绑定表结构 ----------
const bindingFile = readJson('frontend/src/pages/DigitalTwin/data/bedBindings.json');
const bindings = bindingFile.bindings ?? [];
check(bindings.length === OBSERVATION_BED_COUNT,
  `绑定条目数=${bindings.length}，预期 ${OBSERVATION_BED_COUNT} 张留观床位`);

const seenBedIds = new Set();
const seenBedNos = new Set();
for (const b of bindings) {
  check(typeof b.sceneBedId === 'string' && b.sceneBedId.length > 0, '存在缺少 sceneBedId 的记录');
  check(!seenBedIds.has(b.sceneBedId), `sceneBedId 重复：${b.sceneBedId}`);
  seenBedIds.add(b.sceneBedId);

  check(b.bedType === 'OBSERVATION', `${b.sceneBedId} bedType=${b.bedType}，预期 OBSERVATION`);
  check(OBSERVATION_ROOM_IDS.has(b.roomId), `${b.sceneBedId} roomId=${b.roomId}，不属于留观室（f1-r29~f1-r32）`);
  check(!RESCUE_ROOM_IDS.has(b.roomId), `${b.sceneBedId} 位于抢救室，不得登记为留观业务床位`);
  check(b.sourceEntity === 'EmergencyObservation', `${b.sceneBedId} sourceEntity=${b.sourceEntity}，预期 EmergencyObservation`);
  check(b.sourceField === 'bedNo', `${b.sceneBedId} sourceField=${b.sourceField}，预期 bedNo`);

  if (b.bindingStatus === 'BOUND') {
    check(typeof b.bedNo === 'string' && b.bedNo.trim().length > 0,
      `${b.sceneBedId} 标记 BOUND 但 bedNo 为空`);
    check(!seenBedNos.has(b.bedNo), `已确认 bedNo 重复：${b.bedNo}（${b.sceneBedId}）`);
    seenBedNos.add(b.bedNo);
    check(typeof b.evidence === 'string' && b.evidence.trim().length > 0 && !/未发现可验证依据/.test(b.evidence),
      `${b.sceneBedId} 标记 BOUND 但 evidence 仍是“未发现可验证依据”，禁止无证据绑定`);
  } else if (b.bindingStatus === 'UNCONFIRMED') {
    check(b.bedNo === null, `${b.sceneBedId} 标记 UNCONFIRMED 但 bedNo=${b.bedNo}，未确认记录不得预填业务编号`);
    check(typeof b.evidence === 'string' && b.evidence.trim().length > 0,
      `${b.sceneBedId} 标记 UNCONFIRMED 但缺少 evidence 说明`);
  } else {
    errors.push(`${b.sceneBedId} bindingStatus=${b.bindingStatus}，只允许 BOUND / UNCONFIRMED`);
  }
}

// 禁止“b29-01 → 留观-01”式序号推算：已确认 bedNo 不得由 sceneBedId 末尾序号直接等价生成
for (const b of bindings) {
  if (b.bindingStatus !== 'BOUND' || !b.bedNo) continue;
  const tail = String(b.sceneBedId).match(/-(\d+)$/)?.[1];
  const bedTail = String(b.bedNo).match(/(\d+)$/)?.[1];
  const looksDerived = tail && bedTail && Number(tail) === Number(bedTail) && /^留观-\d+$/.test(b.bedNo);
  if (looksDerived) {
    info.push(`${b.sceneBedId} → ${b.bedNo}：bedNo 序号与三维床位序号相同，请人工确认 evidence 确为业务依据而非推算`);
  }
}

// ---------- 2. 与 space-objects.json 对齐 ----------
const spaceObjects = readJson('spatial/mapping/space-objects.json');
const spatialBeds = (spaceObjects.objects ?? []).filter((o) => o.objectType === 'bed');
const observationBeds = spatialBeds.filter((o) => OBSERVATION_ROOM_IDS.has(o.roomId));
check(observationBeds.length === OBSERVATION_BED_COUNT,
  `space-objects.json 留观床位=${observationBeds.length}，预期 ${OBSERVATION_BED_COUNT}`);

for (const b of bindings) {
  const spatial = spatialBeds.find((o) => o.objectId === b.objectId);
  if (!spatial) { errors.push(`space-objects.json 缺少 objectId=${b.objectId}`); continue; }
  check(spatial.name === b.sceneBedId, `${b.objectId} name=${spatial.name}，binding sceneBedId=${b.sceneBedId}`);
  check(spatial.gltfName === b.gltfName, `${b.objectId} gltfName 不一致：space=${spatial.gltfName} binding=${b.gltfName}`);
  check(spatial.roomId === b.roomId, `${b.objectId} roomId 不一致：space=${spatial.roomId} binding=${b.roomId}`);
  check(spatial.businessId === null,
    `${b.objectId} space-objects businessId=${spatial.businessId}，本阶段不修改空间映射，应为 null`);
}
for (const s of observationBeds) {
  check(seenBedIds.has(s.name), `空间映射的留观床位 ${s.name} 未登记到 bedBindings.json`);
}
for (const s of spatialBeds) {
  check(!RESCUE_ROOM_IDS.has(s.roomId) || !seenBedIds.has(s.name),
    `抢救床位 ${s.name} 被错误登记进留观绑定文件`);
}

// ---------- 3. GLB 实际节点 ----------
const glb = fs.readFileSync(path.join(ROOT, 'spatial/models/clinical-floor-1f/clinical-floor-1f.glb'));
check(glb.readUInt32LE(0) === 0x46546c67, 'GLB magic 校验失败');
const jsonLen = glb.readUInt32LE(12);
const gltf = JSON.parse(glb.slice(20, 20 + jsonLen).toString('utf8'));
const nodes = (gltf.nodes ?? []).map((n) => ({ name: n.name, extras: n.extras ?? {} }));
const glbBedNodes = nodes.filter((n) => n.extras.objectType === 'bed');
const glbBedRoots = glbBedNodes.filter((n) => !n.extras.geometryRole);
const glbBedComponents = glbBedNodes.filter((n) => n.extras.geometryRole === 'bed_component');

check(glbBedRoots.length === spatialBeds.length,
  `GLB 床位根节点=${glbBedRoots.length}，space-objects 床位=${spatialBeds.length}`);

for (const b of bindings) {
  const root = glbBedRoots.find((n) => n.extras.objectId === b.objectId);
  check(!!root, `GLB 缺少床位根节点 objectId=${b.objectId}`);
  if (root) {
    check(root.name === b.gltfName, `GLB 根节点 name=${root.name}，预期=${b.gltfName}`);
    check(root.extras.displayName === b.sceneBedId, `GLB 根节点 displayName=${root.extras.displayName}，预期=${b.sceneBedId}`);
    check(root.extras.roomId === b.roomId, `GLB 根节点 roomId=${root.extras.roomId}，预期=${b.roomId}`);
  }
  const components = glbBedComponents.filter((n) => n.extras.objectId === b.objectId);
  check(components.length > 0, `${b.objectId} 缺少可拾取组件节点（geometryRole=bed_component）`);
  for (const c of components) {
    check(c.extras.displayName === b.gltfName, `${c.name} displayName=${c.extras.displayName}，预期=${b.gltfName}`);
    check(c.extras.pickable === true, `${c.name} pickable 不为 true`);
  }
}

// ---------- 4. 前端床位静态数据一致 ----------
const bedSrc = fs.readFileSync(
  path.join(ROOT, 'frontend/src/pages/DigitalTwin/data/floor1Beds.ts'), 'utf8');
const frontendBedIds = new Set(
  [...bedSrc.matchAll(/\{ id: '([^']+)', roomId: '([^']+)'/g)].map((m) => m[1]));
check(frontendBedIds.size === 24, `floor1Beds.ts 床位=${frontendBedIds.size}，预期 24`);
for (const id of seenBedIds) {
  check(frontendBedIds.has(id), `floor1Beds.ts 缺少绑定文件中登记的床位 ${id}`);
}

// ---------- 5. 可选：连接真实后端 ----------
const apiArg = process.argv.find((a) => a.startsWith('--api='));
const apiBase = apiArg ? apiArg.slice('--api='.length) : process.env.TWIN_API_BASE;
if (!apiBase) {
  info.push('未提供 --api，跳过后端 /twin/observation-beds 真实数据校验');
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

    const res = await fetch(`${apiBase}/api/twin/observation-beds`, { headers: { 'X-Auth-Token': token } });
    const body = await res.json();
    check(res.ok && body.code === 0, `/api/twin/observation-beds 失败：HTTP ${res.status} code=${body.code}`);
    const data = body?.data ?? {};

    check(data.sourceEntity === 'EmergencyObservation', `sourceEntity=${data.sourceEntity}，预期 EmergencyObservation`);
    check(data.dataScope === 'dev-seed-sample', `dataScope=${data.dataScope}，必须标注开发环境样例数据`);
    check(Array.isArray(data.records), 'records 不是数组');
    check(data.activeObservationCount === (data.records ?? []).length,
      `activeObservationCount=${data.activeObservationCount} 与 records 数=${(data.records ?? []).length} 不一致`);

    // 隐私边界：不返回任何个人信息字段
    const forbidden = ['patientName', 'name', 'idCard', 'phone', 'diagnosis', 'obsDiagnosis', 'patientId', 'visitId'];
    const raw = JSON.stringify(data);
    for (const key of forbidden) {
      check(!new RegExp(`"${key}"\\s*:`).test(raw), `响应中出现疑似个人信息字段 "${key}"`);
    }

    // 状态口径：records 必须全部为在观且未离观
    for (const r of data.records ?? []) {
      check(r.status === 'OBSERVING', `记录 bedNo=${r.bedNo} status=${r.status}，非在观记录不应返回`);
      check(r.dischargeTime === null, `记录 bedNo=${r.bedNo} 已有离观时间，不应计入当前在观`);
    }

    // 未确认映射不得匹配任何业务数据
    const confirmed = new Set(bindings.filter((b) => b.bindingStatus === 'BOUND' && b.bedNo).map((b) => b.bedNo));
    const activeBedNos = new Set(data.activeBedNos ?? []);
    const matched = [...confirmed].filter((no) => activeBedNos.has(no));
    check(matched.length === confirmed.size || confirmed.size === 0,
      `已确认 bedNo 未全部出现在后端在观床号中：${[...confirmed].filter((n) => !activeBedNos.has(n)).join('、')}`);
    if (data.duplicateActiveBedNos?.length) {
      info.push(`后端存在同一床号多条在观记录：${data.duplicateActiveBedNos.join('、')}（前端应显示需人工核对）`);
    }

    info.push(`后端在观记录 ${data.activeObservationCount} 条 / 总记录 ${data.totalRecordCount} 条 / 在观床号 ${JSON.stringify(data.activeBedNos ?? [])}`);
    info.push(`已确认映射 ${confirmed.size} 条，未确认 ${bindings.length - confirmed.size} 条（未确认床位前端只显示“业务数据未关联”）`);
  } catch (e) {
    errors.push(`后端校验异常：${e instanceof Error ? e.message : String(e)}`);
  }
}

// ---------- 6. 输出 ----------
console.log('=== 留观床位空间—业务绑定校验 ===');
for (const b of bindings) {
  console.log(`  ${b.sceneBedId}  ${b.gltfName.padEnd(11)} room=${b.roomId}  status=${b.bindingStatus.padEnd(11)} bedNo=${b.bedNo ?? 'null'}`);
}
for (const line of info) console.log(`  · ${line}`);
if (errors.length) {
  console.error(`\nFAIL：发现 ${errors.length} 个问题`);
  for (const e of errors) console.error(`  - ${e}`);
  process.exit(1);
}
console.log('\nPASS：留观床位绑定、空间映射与 GLB 节点一致');
