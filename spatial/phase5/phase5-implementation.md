# Phase 5 实施记录

- 将园区 GLB 与 1F GLB 发布到 `frontend/public/models/`。
- 新建 `GlbScene.tsx`：GLTFLoader 进度/错误显示、模型包围盒相机适配、OrbitControls、Raycaster、ResizeObserver、卸载保护、RAF 与 GPU 资源释放。
- 页面园区视图和楼层视图改为加载对应 GLB；房间 extras 映射到既有 `rooms` 并继续复用 RoomDetailModal。
- 未修改数据库、API 契约、模型源文件、对象 ID 或床位/设备状态数据。

局限：本次拾取支持已确认的建筑/房间身份；床位及设备详情面板的 UI 尚未增加。园区患者标记和旧程序化场景的状态着色尚未迁入 GLB 场景。不得将其记作完整验收通过。
