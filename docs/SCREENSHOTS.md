# 人工截图指南

> 自动化截图工具因浏览器渲染器节流不可用，以下为人工截图清单。

## 启动前置
1. 确认 PostgreSQL 服务运行（5432）
2. 启动 AI 服务：`ai-service/.venv310/Scripts/python.exe rag_main.py`（8002）
3. 启动后端：`backend` 目录 `mvn spring-boot:run`（8080），**需先设环境变量** `JWT_SECRET=任意32位以上字符串`
4. 启动前端：`frontend` 目录 `npm run dev`（5173）

## 登录
- 浏览器访问 http://localhost:5173
- 账号：admin / 123456

## 推荐截图清单（按顺序）

| 序号 | 页面 | URL | 截图要点 |
|---|---|---|---|
| 1 | 登录页 | http://localhost:5173 | 智慧医院登录界面 |
| 2 | 数据驾驶舱(IOC) | 登录后默认页 | 运营指挥中心大屏 |
| 3 | 知识库 RAG | /knowledge | 文档列表 + 问答框 + 答案带引用 |
| 4 | 智能数据分析 | /nl-query | 输入"各科室就诊量"展示 SQL+表格 |
| 5 | 数据治理中心 | /data-governance | 质量评分 + 脱敏结果 |
| 6 | 系统管理 | /system | 用户列表 + 角色权限 |
| 7 | 数字孪生医院 | /spatial | 三维可视化 |

## 建议
- 用 Windows 截图工具（Win+Shift+S）截取整页
- 保存到 docs/screenshots/ 目录，命名如 `03-knowledge-rag.png`
- 截图前确保页面已完全加载（有数据展示）
