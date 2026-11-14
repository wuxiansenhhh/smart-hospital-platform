# 园区模型 GLB 验证报告（阶段三）

> 由 `build_hospital_campus.py` 自动生成。验证方式：导出 GLB 后在**全新空场景重新导入**并逐项检查。

## 1. 文件
- GLB：`spatial\models\campus\hospital-campus.glb`，大小 **0.478 MB**（预算 ≤ 15 MB）
- 渲染引擎（预览图）：`BLENDER_EEVEE`；建模+渲染+导出总耗时 15s

## 2. 规模统计（重新导入实测）
| 指标 | 数值 | 预算 |
|---|---|---|
| 节点（对象）总数 | 180 | — |
| Mesh 对象数 | 165 | — |
| 唯一网格数 | 39 | — |
| 三角面总数 | 8,952 | < 80,000 |
| 材质数 | 32 | — |
| 贴图数 | 0 | 0（全程序化材质） |

## 3. 模型包围盒（Blender/Three 等值坐标，米）
- X（= three.x）：-75.0 ~ 75.0
- Z（= three.y，高度）：-0.2 ~ 27.95
- Y（= -three.z）：-55.0 ~ 55.0

## 4. 建筑根节点（7 栋，名称 = gltfName，逐一核对）
| gltfName | 根位置 | 网格包围盒中心 | 网格数 | extras（→Three.js userData） |
|---|---|---|---|---|
| BLDG-ADMIN | [28.0, -14.0, 0.0] | [28.0, -15.09, 8.38] | 1 | objectId=obj-building-b-admin, objectType=building, buildingId=b-admin, displayName=行政办公楼, floors=4 |
| BLDG-EMERGENCY | [-18.0, -20.0, 0.0] | [-18.0, -21.49, 4.97] | 1 | objectId=obj-building-b-emergency, objectType=building, buildingId=b-emergency, displayName=急诊急救中心, floors=2 |
| BLDG-INPATIENT | [16.0, 8.0, 0.0] | [16.0, 9.15, 13.98] | 1 | objectId=obj-building-b-inpatient, objectType=building, buildingId=b-inpatient, displayName=住院大楼, floors=7 |
| BLDG-LOGISTICS | [-30.0, -6.0, 0.0] | [-29.05, -6.79, 5.9] | 1 | objectId=obj-building-b-logistics, objectType=building, buildingId=b-logistics, displayName=后勤保障楼, floors=3 |
| BLDG-MEDICALTECH | [4.0, -12.0, 0.0] | [2.75, -12.0, 7.28] | 1 | objectId=obj-building-b-medicaltech, objectType=building, buildingId=b-medicaltech, displayName=医技楼, floors=3 |
| BLDG-OUTPATIENT | [-20.0, 12.0, 0.0] | [-20.0, 10.35, 10.37] | 1 | objectId=obj-building-b-outpatient, objectType=building, buildingId=b-outpatient, displayName=门诊综合楼, floors=5 |
| BLDG-PHARMACY | [8.0, 22.0, 0.0] | [7.11, 22.0, 4.55] | 1 | objectId=obj-building-b-pharmacy, objectType=building, buildingId=b-pharmacy, displayName=药库物流中心, floors=2 |

## 5. 命名合规
- 建筑根节点问题：**0**（无，7 栋全部唯一命中）
- 含 `.001` 类自动后缀的节点：**0**（无）

## 6. 环境对象统计（建模日志）
- 道路段 9、标线 67、树木 52、路灯 7

## 7. 结论
- 7 个 BLDG-* 根节点在 GLB 重新导入后**存在且唯一**，位置与 space-objects.json 一致；
- `objectId / objectType / buildingId / displayName / floors` 通过 glTF extras 保留，Three.js GLTFLoader 将自动落入 `userData`，兼容现有沿父链拾取 `userData.buildingId` 的方式；
- 环境对象不带任何业务 ID（仅分组 Empty 标 `objectType=environment`），不与业务对象混淆。