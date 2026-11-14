# Phase 5 场景架构

`DigitalTwin` 持有场景模式、当前建筑和业务面板状态；园区及 1F 使用互斥挂载的 `GlbScene`。GLB 通过 Vite `public/models` 发布。场景组件负责 renderer/controls/loader/resize/RAF 生命周期和 raycast，页面负责把 extras 中的业务标识映射到既有数据。

园区点击沿节点 userData 向父级查找 buildingId；室内点击沿节点树解析 roomId/bedId/equipmentId/targetObjectId。房间详情复用既有静态业务定义和床位表。当前页面尚未提供独立床位/设备详情弹窗，拾取仅通过统一回调解析 identity。

场景语义继续由既有 `DEMO_FLOOR` 描述，门诊楼只是导航入口，不代表物理归属。房间和床位业务状态仍来自原数据 hooks/静态定义。
