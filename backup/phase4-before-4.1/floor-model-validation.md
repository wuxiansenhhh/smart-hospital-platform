# 1F 综合医疗演示楼层 GLB 验证报告（阶段四）

> 由 `build_clinical_floor_1f.py` 自动生成。验证方式：导出 GLB 后在 **全新空场景重新导入** 并逐项检查。

## 1. 文件
- GLB：`spatial\models\clinical-floor-1f\clinical-floor-1f.glb`，大小 **2.15 MB**（预算 ≤ 15 MB）

## 2. 规模统计（重新导入实测）
| 指标 | 数值 | 预算 |
|---|---|---|
| 节点总数 | 1541 | — |
| Mesh 对象 | 1437 | — |
| 唯一网格 | 1437 | — |
| 三角面 | 18,620 | < 150,000 |
| 材质 | 32 | — |
| 贴图 | 0 | 0 |

## 3. 核心业务节点检查
- 期望房间根：**68**  → 68 命中
- 期望床位根：**24**  → 24 命中
- 期望设备根：**4**  → 4 命中
- 缺失根：**0**（无）
- 节点重名：**0**（无）
- 含 `.001` 自动后缀：**10** ['BED_foot.001', 'BED_foot.002', 'BED_foot.003', 'BED_foot.004', 'BED_foot.005', 'BED_foot.006', 'BED_foot.007', 'BED_foot.008', 'BED_foot.009', 'BED_frame1.001']

## 4. 房间位置抽查（Blender 中心 vs 原始 floor.json）
| gltfName | Blender 中心 (x, -z) | 原始 (x, z) | delta(x, z) 是否 < 0.15m |
|---|---|---|---|
| ROOM-F1-R01 | [-16.0, 8.0, 0.0] | [-16, 8] | 0.0,0.0 |
| ROOM-F1-R02 | [-24.0, 14.0, 0.0] | [-24, 14] | 0.0,0.0 |
| ROOM-F1-R03 | [-20.0, 14.0, 0.0] | [-20, 14] | 0.0,0.0 |
| ROOM-F1-R04 | [-16.0, 14.0, 0.0] | [-16, 14] | 0.0,0.0 |
| ROOM-F1-R05 | [-12.0, 14.0, 0.0] | [-12, 14] | 0.0,0.0 |
| ROOM-F1-R06 | [-26.0, 8.0, 0.0] | [-26, 8] | 0.0,0.0 |
| ROOM-F1-R07 | [-26.0, 4.0, 0.0] | [-26, 4] | 0.0,0.0 |
| ROOM-F1-R08 | [8.0, 16.0, 0.0] | [8, 16] | 0.0,0.0 |
| ROOM-F1-R09 | [14.0, 16.0, 0.0] | [14, 16] | 0.0,0.0 |
| ROOM-F1-R10 | [20.0, 16.0, 0.0] | [20, 16] | 0.0,0.0 |
| … | （58 个房间省略） | | |

## 5. 床位归属（世界中心在所属房间 footprint 内）
- 24/24 张床位置正确

## 6. extras 抽样（→ Three.js userData）
- **BED-B25-01**：{'objectId': 'obj-bed-b25-01', 'objectType': 'bed', 'buildingId': 'b-outpatient', 'roomId': 'f1-r25', 'floorId': 'b-outpatient-f1', 'businessId': 'b25-01', 'displayName': 'b25-01'}
- **EQUIP-CT-001**：{'objectId': 'obj-equip-ct', 'objectType': 'equipment', 'buildingId': 'b-outpatient', 'roomId': 'f1-r37', 'floorId': 'b-outpatient-f1', 'businessId': 'CT', 'displayName': 'CT', 'placementSource': 'derived-for-visualization'}
- **ROOM-F1-R25**：{'objectId': 'obj-room-f1-r25', 'objectType': 'room', 'buildingId': 'b-outpatient', 'roomId': 'f1-r25', 'floorId': 'b-outpatient-f1', 'displayName': '抢救室 1', 'placementSource': 'derived-for-visualization', 'doorSide': 'north'}

## 7. 问题
- 总问题：**0**（无）

## 8. 结论
- 96 个核心业务根节点（68 room + 24 bed + 4 equip）全部命中、命名唯一、extras 完整；
- 床位位置来自 floor.json 的精确局部坐标，设备位置来自房间中心推导（derived-for-visualization）；
- 本阶段写回的床位/设备精确 position 将用于后续 build-space-map.mjs 生成的 space-objects.json。