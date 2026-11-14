# -*- coding: utf-8 -*-
# Hospital Spatial Data 校验脚本（Python，无第三方依赖）
# 运行：python validate.py
import json
import os
import sys

if hasattr(sys.stdout, 'reconfigure'):
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')

BASE = os.path.dirname(os.path.abspath(__file__))
SCHEMA_VERSION = '1.0.0'


def load(rel):
    with open(os.path.join(BASE, rel), encoding='utf-8') as f:
        return json.load(f)


hospital = load('hospital.json')
buildings = load('buildings.json')
floor = load(os.path.join('floors', 'demo-1f', 'floor.json'))
zones = load(os.path.join('floors', 'demo-1f', 'zones.json'))
bindings = load(os.path.join('floors', 'demo-1f', 'bindings.json'))
templates = load(os.path.join('templates', 'roomTemplates.json'))
assets = load(os.path.join('assets', 'assets.json'))

errors = []
warnings = []

# 1. schemaVersion
for label, obj in [
    ('hospital.json', hospital),
    ('buildings.json', buildings),
    ('floor.json', floor),
    ('zones.json', zones),
    ('bindings.json', bindings),
    ('roomTemplates.json', templates),
    ('assets.json', assets),
]:
    if obj.get('schemaVersion') != SCHEMA_VERSION:
        errors.append('%s: schemaVersion=%s (期望 %s)' % (label, obj.get('schemaVersion'), SCHEMA_VERSION))

building_ids = set(b['id'] for b in buildings['buildings'])
floor_ids = set()
for b in buildings['buildings']:
    for f in b['floors']:
        floor_ids.add(f['id'])

room_ids = set(r['id'] for r in floor['rooms'])
bed_ids = set(b['id'] for b in floor['beds'])

# 2. ID 唯一
seen = {}


def collect_id(i, label):
    if i in seen:
        errors.append('ID 重复: "%s"（%s 与 %s 冲突）' % (i, label, seen[i]))
    else:
        seen[i] = label


for b in buildings['buildings']:
    collect_id(b['id'], 'building')
for b in buildings['buildings']:
    for f in b['floors']:
        collect_id(f['id'], 'floor')
for r in floor['rooms']:
    collect_id(r['id'], 'room')
for b in floor['beds']:
    collect_id(b['id'], 'bed')
for z in zones['zones']:
    collect_id(z['id'], 'zone')
for d in bindings.get('deviceToEquipment', {}):
    collect_id(d, 'device')

# 3. Room parent + 7. 尺寸 + template
template_types = set(t['type'] for t in templates['roomTemplates'])
for r in floor['rooms']:
    if r['buildingId'] not in building_ids:
        errors.append('Room %s: buildingId "%s" 不存在' % (r['id'], r['buildingId']))
    if r['floorId'] not in floor_ids:
        errors.append('Room %s: floorId "%s" 不存在' % (r['id'], r['floorId']))
    if not (r.get('width', 0) > 0):
        errors.append('Room %s: width 必须 > 0' % r['id'])
    if not (r.get('depth', 0) > 0):
        errors.append('Room %s: depth 必须 > 0' % r['id'])
    if not (r.get('height', 0) > 0):
        errors.append('Room %s: height 必须 > 0' % r['id'])
    if r['template'] not in template_types:
        warnings.append('Room %s: template "%s" 未在 roomTemplates.json 中定义' % (r['id'], r['template']))

# 4. Bed roomId + 8. 坐标
for b in floor['beds']:
    if b['roomId'] not in room_ids:
        errors.append('Bed %s: roomId "%s" 不存在' % (b['id'], b['roomId']))
    p = b.get('position', {})
    if not all(isinstance(p.get(k), (int, float)) for k in ('x', 'y', 'z')):
        errors.append('Bed %s: 坐标 position 缺失或非数值' % b['id'])

# 5. Device roomId
for device_id, info in bindings.get('deviceToEquipment', {}).items():
    if not info.get('roomId'):
        errors.append('Device %s: 缺少 roomId' % device_id)
    elif info['roomId'] not in room_ids:
        errors.append('Device %s: roomId "%s" 不存在' % (device_id, info['roomId']))

# 6. Zone 引用
for z in zones['zones']:
    for rid in z['roomIds']:
        if rid not in room_ids:
            errors.append('Zone %s: roomId "%s" 不存在' % (z['id'], rid))

# 资产引用
asset_ids = set(a['assetId'] for a in assets['assets'])
for t in templates['roomTemplates']:
    for f in t.get('furnishing', []):
        if f['assetId'] not in asset_ids:
            warnings.append('Template %s: assetId "%s" 未注册' % (t['type'], f['assetId']))
    for e in t.get('equipment', []):
        if e['assetId'] not in asset_ids:
            warnings.append('Template %s: assetId "%s" 未注册' % (t['type'], e['assetId']))

# 楼层标高公式
for b in buildings['buildings']:
    for f in b['floors']:
        expected = (f['floorNo'] - 1) * b['floorHeight']
        if abs(f['elevation'] - expected) > 0.001:
            errors.append('Floor %s: elevation=%s, 应为 (floorNo-1)*floorHeight=%s' % (f['id'], f['elevation'], expected))

counts = {
    'buildings': len(building_ids),
    'floors': len(floor_ids),
    'rooms': len(room_ids),
    'beds': len(bed_ids),
    'zones': len(zones['zones']),
    'devices': len(bindings.get('deviceToEquipment', {})),
    'templates': len(templates['roomTemplates']),
    'assets': len(assets['assets']),
}

print('=== Hospital Spatial Data 校验报告 ===')
print(json.dumps(counts, ensure_ascii=False, indent=2))
print('错误: %d 条' % len(errors))
for e in errors:
    print('  [ERROR] ' + e)
print('警告: %d 条' % len(warnings))
for w in warnings:
    print('  [WARN] ' + w)
print('结果: %s' % ('通过' if not errors else '失败'))
sys.exit(0 if not errors else 1)
