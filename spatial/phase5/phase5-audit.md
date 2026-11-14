# Phase 5 项目审查

审查日期：2026-11-12

## 页面与 Three.js

- React 页面入口为 `frontend/src/pages/DigitalTwin/index.tsx`，由 `CampusScene` 与 `TwinScene` 两个独立组件构成，Segmented 控制园区/楼层视图。
- 两个场景目前均在组件 effect 中创建 renderer、相机、controls 与动画循环，并在卸载时释放 renderer/controls/RAF/事件监听。
- 园区 `CampusScene` 通过 `buildBuildingMesh` 程序化生成建筑；建筑可点击下钻。楼层 `TwinScene` 通过 `builders.ts` 程序化生成房间、家具、床位、设备；点击地板 roomId 触发详情。
- Three.js 版本 0.185.1；未发现 GLTFLoader 或 GLB 静态资源引用。Vite 默认 public 静态目录可用于发布模型。

## 模型与映射

- `spatial/models/campus/hospital-campus.glb` 存在，501,736 bytes；`clinical-floor-1f.glb` 存在，2,618,372 bytes。
- 园区根对象按 `BLDG-OUTPATIENT` 等命名，业务映射函数在 `data/twinMapping.ts`。
- 室内业务身份由 GLB 节点 extras 提供，包含 roomId/bedId/objectId/objectType/targetObjectId/pickable 等；业务清单仍分别来自 `floor1Rooms.ts`、`floor1Beds.ts` 与 twin API。
- 映射规范声明 7 building、26 floor、68 room、24 bed、4 equipment，总计 129 objects。1F 是 `aggregated-demo-floor`，navigationEntryBuildingId 是入口导航语义，不能解读为真实物理隶属。
- 设备摆位来自 `derived-for-visualization`，床位为现有演示静态数据，不是住院 Bed 实体。

## API 与数据

- `useTwinData` 调用既有 twin overview/equipment 聚合；页面继续向场景提供 examRooms/doctors；园区由 `useCampusData` 提供患者/设备/指标。
- 房间静态定义与床位演示数据来自前端 TS。当前没有将 24 张演示急诊床位关联到住院 Bed 表的依据。
- 本阶段不改 API、数据库或业务状态来源；只以 GLB 节点 extras 做拾取并按业务 ID 查询现有前端定义/接口数据。

## 可复用与需改造

- 保留页面、API hooks、状态色、详情面板、楼层切换 UI 和业务定义。
- 园区切换为加载已验收园区 GLB；仅门诊楼作为 1F 演示场景入口，其他楼提示暂无已接入室内模型。
- 楼层切换为加载 GLB；从可拾取几何 extras 向上查找业务目标，并将 room/bed/equipment 选择回调页面。
- 两个场景用 React 条件挂载互斥，GLB loader 使用加载状态、进度、错误态和组件卸载保护；共享 loader cache，不手动释放缓存源几何。

## 兼容性与建议架构

- Three.js `GLTFLoader` 使用 `three/addons/loaders/GLTFLoader.js`，与现有 addons 导入方式一致。
- 模型通过 Vite `public/models/...` URL 发布，避免运行时跨目录取文件。
- 材质状态着色需避免修改共享 GLB 材质：为每个业务对象克隆可变材质或只用选中轮廓高亮。
- 建议保持 `DigitalTwin` 做场景状态和详情面板，`CampusScene`/`TwinScene` 专注渲染与拾取，`data/twinMapping.ts` 继续作为 ID 规范层。
- 当前 GLB 是否具体包含约定的完整节点清单，应以随附验证脚本结果和运行时解析为准；交互回调对缺失节点安全降级。
