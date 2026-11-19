#!/usr/bin/env node
/**
 * 阶段 6.2C：急诊留观床位唯一真源 → 后端资源副本生成器。
 *
 * 唯一真源：spatial/mapping/emergency-beds.json（只允许人工维护此文件）
 * 生成物：  backend/src/main/resources/demo/emergency-beds.json（禁止人工编辑）
 *
 * 用法：
 *   node spatial/tools/build-emergency-beds.mjs           # 生成/覆盖后端副本
 *   node spatial/tools/build-emergency-beds.mjs --check   # 只校验副本是否与真源一致
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '../..');
const SOURCE = path.join(ROOT, 'spatial/mapping/emergency-beds.json');
const TARGET = path.join(ROOT, 'backend/src/main/resources/demo/emergency-beds.json');

const expected = JSON.stringify(JSON.parse(fs.readFileSync(SOURCE, 'utf8')), null, 2) + '\n';
const checkOnly = process.argv.includes('--check');

if (checkOnly) {
  const actual = fs.existsSync(TARGET) ? fs.readFileSync(TARGET, 'utf8') : null;
  if (actual === expected) {
    console.log(`PASS：后端副本与真源一致（${TARGET}）`);
  } else {
    console.error(actual === null
      ? `FAIL：后端副本不存在：${TARGET}`
      : `FAIL：后端副本与真源不一致，请运行 node spatial/tools/build-emergency-beds.mjs 重新生成`);
    process.exit(1);
  }
} else {
  fs.mkdirSync(path.dirname(TARGET), { recursive: true });
  fs.writeFileSync(TARGET, expected, 'utf8');
  console.log(`已生成后端副本：${path.relative(ROOT, TARGET)}`);
}
