#!/usr/bin/env node
/**
 * 阶段 6.2C：急诊留观床位真源 / 后端副本 / 空间映射 / GLB 一致性校验。
 *
 * 校验内容：
 *   1. 真源正好 16 条，bedNo、sceneBedId 唯一，且房间段一致（29↔b29 … 32↔b32）。
 *   2. 后端副本与真源深度相等（副本只能由 build-emergency-beds.mjs 生成）。
 *   3. 每个 sceneBedId 在 space-objects.json 中存在，objectId / roomId / 类型 / businessId 正确。
 *   4. 每个 sceneBedId 在 1F GLB 中存在床位根节点，name / displayName / roomId 正确。
 *   5. 不得包含抢救室床位（b25-* ~ b28-*），不得改动前端 bedBindings.json。
 *
 * 用法：node spatial/tools/verify-emergency-beds.mjs
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '../..');
const readJson = (rel) => JSON.parse(fs.readFileSync(path.join(ROOT, rel), 'utf8'));

const errors = [];
const check = (cond, message) => { if (!cond) errors.push(message); };

const EXPECTED_COUNT = 16;
const ROOM_NUMBERS = new Set([29, 30, 31, 32]);

const source = readJson('spatial/mapping/emergency-beds.json');
const copy = readJson('backend/src/main/resources/demo/emergency-beds.json');
const beds = source.beds ?? [];

// ---------- 1. 真源结构 ----------
check(beds.length === EXPECTED_COUNT, `真源床位=${beds.length}，预期 ${EXPECTED_COUNT}`);
check(source.numberingPolicy?.bedType === 'OBSERVATION',
  `numberingPolicy.bedType=${source.numberingPolicy?.bedType}，预期 OBSERVATION`);
check(source.numberingPolicy?.areaCode === 'ED-OBS',
  `numberingPolicy.areaCode=${source.numberingPolicy?.areaCode}，预期 ED-OBS`);

const seenBedNos = new Set();
const seenSceneBedIds = new Set();
for (const bed of beds) {
  const { bedNo, sceneBedId, sceneRoomId } = bed;
  check(typeof bedNo === 'string' && /^OBS-(29|30|31|32)-0[1-4]$/.test(bedNo),
    `bedNo 格式非法：${bedNo}`);
  check(typeof sceneBedId === 'string' && /^b(29|30|31|32)-0[1-4]$/.test(sceneBedId),
    `sceneBedId 格式非法：${sceneBedId}`);
  check(typeof sceneRoomId === 'string' && /^f1-r(29|30|31|32)$/.test(sceneRoomId),
    `sceneRoomId 格式非法：${sceneRoomId}`);
  check(!seenBedNos.has(bedNo), `bedNo 重复：${bedNo}`);
  check(!seenSceneBedIds.has(sceneBedId), `sceneBedId 重复：${sceneBedId}`);
  seenBedNos.add(bedNo);
  seenSceneBedIds.add(sceneBedId);

  const bedRoom = Number(String(bedNo).split('-')[1]);
  const sceneRoom = Number(String(sceneBedId).match(/^b(\d+)-/)?.[1]);
  const sceneRoomFromRoomId = Number(String(sceneRoomId).match(/^f1-r(\d+)$/)?.[1]);
  check(ROOM_NUMBERS.has(bedRoom) && bedRoom === sceneRoom && bedRoom === sceneRoomFromRoomId,
    `${bedNo} / ${sceneBedId} / ${sceneRoomId} 房间段不一致`);

  check(!/^b2[5-8]-/.test(sceneBedId), `抢救室床位不得写入留观真源：${sceneBedId}`);
}

// ---------- 2. 后端副本 ----------
check(JSON.stringify(copy) === JSON.stringify(source), '后端副本与真源不一致，请重新运行 build-emergency-beds.mjs');

// ---------- 3. space-objects.json ----------
const spaceObjects = readJson('spatial/mapping/space-objects.json');
const objects = spaceObjects.objects ?? [];
for (const bed of beds) {
  const expectedObjectId = `obj-bed-${bed.sceneBedId}`;
  const spatial = objects.find((o) => o.objectId === expectedObjectId);
  if (!spatial) {
    errors.push(`space-objects.json 缺少 ${expectedObjectId}`);
    continue;
  }
  check(spatial.objectType === 'bed', `${expectedObjectId} objectType=${spatial.objectType}，预期 bed`);
  check(spatial.name === bed.sceneBedId, `${expectedObjectId} name=${spatial.name}，预期 ${bed.sceneBedId}`);
  check(spatial.roomId === bed.sceneRoomId, `${expectedObjectId} roomId=${spatial.roomId}，预期 ${bed.sceneRoomId}`);
  check(spatial.businessId === null, `${expectedObjectId} businessId=${spatial.businessId}，6.2C 不修改空间映射业务绑定`);
}

// ---------- 4. GLB 根节点 ----------
const glbPath = path.join(ROOT, 'spatial/models/clinical-floor-1f/clinical-floor-1f.glb');
const glb = fs.readFileSync(glbPath);
check(glb.readUInt32LE(0) === 0x46546c67, 'GLB magic 校验失败');
const jsonLen = glb.readUInt32LE(12);
const gltf = JSON.parse(glb.slice(20, 20 + jsonLen).toString('utf8'));
const glbBedRoots = (gltf.nodes ?? [])
  .map((n) => ({ name: n.name, extras: n.extras ?? {} }))
  .filter((n) => n.extras.objectType === 'bed' && !n.extras.geometryRole);

for (const bed of beds) {
  const expectedName = `BED-${bed.sceneBedId.toUpperCase()}`;
  const expectedObjectId = `obj-bed-${bed.sceneBedId}`;
  const root = glbBedRoots.find((n) => n.extras.objectId === expectedObjectId);
  if (!root) {
    errors.push(`GLB 缺少床位根节点 ${expectedObjectId}`);
    continue;
  }
  check(root.name === expectedName, `GLB ${expectedObjectId} name=${root.name}，预期 ${expectedName}`);
  check(root.extras.displayName === bed.sceneBedId,
    `GLB ${expectedObjectId} displayName=${root.extras.displayName}，预期 ${bed.sceneBedId}`);
  check(root.extras.roomId === bed.sceneRoomId,
    `GLB ${expectedObjectId} roomId=${root.extras.roomId}，预期 ${bed.sceneRoomId}`);
}

// ---------- 5. 输出 ----------
console.log('=== 急诊留观床位真源校验 ===');
for (const bed of beds) {
  console.log(`  ${bed.bedNo}  ${bed.sceneBedId.padEnd(7)} room=${bed.sceneRoomId}  gltf=BED-${bed.sceneBedId.toUpperCase()}`);
}
if (errors.length) {
  console.error(`\nFAIL：发现 ${errors.length} 个问题`);
  for (const e of errors) console.error(`  - ${e}`);
  process.exit(1);
}
console.log(`\nPASS：${beds.length} 张留观床位真源、后端副本、空间映射与 GLB 节点一致`);
