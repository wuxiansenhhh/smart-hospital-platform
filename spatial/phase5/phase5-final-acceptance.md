# Phase 5 最终验收记录

日期：2026-11-12（运行验收补记）

## 已完成与修改文件

- 新增/更新 `GlbScene.tsx`：GLTFLoader、加载进度/错误、相机适配、Raycaster extras 向父链解析、空白取消、ResizeObserver、RAF/controls/renderer/GPU 清理。
- 更新 `DigitalTwin/index.tsx`：园区点击仅门诊楼进入演示楼层；其余建筑提示室内模型未接入；床位详情与设备详情面板；展示演示场景及推导设备位置提示。
- 更新 `App.tsx`：数字孪生路由 lazy import。
- 发布模型于 `frontend/public/models/{campus,clinical-floor-1f}/`。
- 新增 `verify-phase5-pick-coverage.cjs` 与本目录文档。

## 检查结果

| 项目 | 结果 |
|---|---|
| GLB 核心业务节点覆盖 | PASS：建筑 7/7、房间 68/68、床位 24/24、设备 4/4 |
| 房间模型几何 metadata | PASS：既有验证脚本显示 68/68 可拾取几何 |
| 床位/设备 metadata | PASS：独立脚本逐根节点检查 objectId/objectType/roomId |
| 园区模型结构 | PASS：7 建筑根节点且均有 buildingId extras |
| TypeScript | PASS：`npm run typecheck` |
| ESLint | 未配置 lint 脚本 |
| Vite production build | PASS |
| 生产 JS | 679.57 kB + 2,084.87 kB（gzip 178.03 kB + 648.39 kB）；仍有 >500 kB chunk 警告 |
| 模型静态请求路径 | 资源已位于 Vite public 目录；未运行浏览器 HTTP 检查 |
| 浏览器真实交互 / WebGL | 未执行：当前轮次没有可用已登录运行浏览器会话 |
| 连续 10 次场景切换 / 内存观测 | 未执行浏览器测量；cleanup 已静态检查但不等于运行验收 |
| 真实 React 页面截图 | 未生成 |

## 本次真实运行尝试

- 前端启动：`npm.cmd run dev -- --host 127.0.0.1` 成功，Vite 报告 `http://127.0.0.1:5173/` ready。
- 后端启动：Maven 编译阶段完成并进入 Spring Boot；Tomcat 创建本地网络管道时失败，根因日志为 `java.net.SocketException: Permission denied: connect`。因此后端 API/登录无法提供。
- 浏览器工具：在 Codex IAB 打开 `http://127.0.0.1:5173/login` 返回 `net::ERR_CONNECTION_TIMED_OUT`。虽然 Vite 进程报告 ready，该浏览器环境无法连接沙箱内回环地址。
- 结论：未获得真实浏览器页面，不能执行登录、WebGL、建筑/房间/床/设备鼠标拾取、提示/高亮/空白取消、10 次切换、Console/Network 检查或截图。`screenshots/` 不创建伪截图。
- 性能观察：没有页面运行，无法观察 JS heap 或 GPU/资源变化；当前仅保留代码 cleanup 静态检查。

本次运行验收分类：代码验证 PASS；模型文件验证 PASS；浏览器验证 BLOCKED（本地回环连接受限且后端监听被权限拒绝）；性能验证 NOT RUN。

## 明确限制

- 本报告不宣称浏览器交互、拾取像素覆盖、场景切换或内存验收通过。
- 设备状态从现有 TwinEquipment 或 overview examRooms 读取；位置标明为推导展示位置。床位状态明确注明静态演示数据，非住院 Bed 实体。
- 浏览器运行和截图需要可用的运行服务及登录态；后续应按阶段任务书执行逐对象点击验证。
