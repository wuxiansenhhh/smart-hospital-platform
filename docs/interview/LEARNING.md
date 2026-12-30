# 项目学习与面试手册

> 面向：使用 AI 编程工具辅助开发的学生，准备 AI 应用开发 / 数据治理 / 信息化岗位求职。
> 原则：所有讲解对应真实代码文件、类名、函数名，不空谈理论。

---

## 一、从零理解系统架构（先看全局）

### 1.1 四个进程怎么协作
```
[React 5173] --HTTP--> [Spring Boot 8080] --代理--> [Python FastAPI 8002]
                            |                            |
                            |                            └--> [PostgreSQL 5432: pgvector]
                            └--> [H2 内存库(默认)/PG dev]
```
- **Spring Boot 不直接调 AI 逻辑**，它只做：① JWT 认证 ② 业务数据 CRUD ③ 把 `/api/knowledge/*`、`/api/analytics/*` 请求**代理转发**给 Python 服务。
- **Python 服务**才是 AI 大脑：RAG 检索、SQL 生成、智能体路由。
- 这种"后端代理 + AI 独立服务"的拆分是重点，面试常问"为什么 Java 里不直接写 RAG"。

### 1.2 为什么这样拆？（面试题答案）
1. Python 有成熟的 AI 生态（sentence-transformers、psycopg2），Java 生态做向量检索麻烦。
2. AI 服务可独立扩缩容、独立重启，不影响医院核心业务。
3. Java 守住业务稳定性和安全边界（认证、权限），Python 负责实验性 AI。

---

## 二、核心代码阅读顺序（按这个顺序读，3 天能懂）

| 顺序 | 文件 | 读什么 |
|---|---|---|
| 1 | `backend/.../security/JwtTokenProvider.java` | 看 JWT 怎么签发/校验（~60行） |
| 2 | `backend/.../controller/KnowledgeController.java` | 看后端怎么代理 Python |
| 3 | `ai-service/app/llm/client.py` | 看统一 LLM 客户端（超时/重试/Token统计） |
| 4 | `ai-service/app/rag/retriever.py` | 看 BM25 + 向量检索 + RRF 融合 |
| 5 | `ai-service/app/rag/store.py` | 看 pgvector 怎么存 512 维向量 |
| 6 | `ai-service/app/rag/generator.py` | 看双层门控拒答 |
| 7 | `ai-service/app/text2sql/engine.py` | 看 SQL 安全校验 |
| 8 | `ai-service/app/agents/supervisor_agent.py` | 看智能体意图路由 |
| 9 | `backend/.../service/DataQualityService.java` | 看数据治理规则引擎 |

---

## 三、模块间调用链（前端→后端→AI→数据库）

### RAG 问答完整链路（背下来）
```
KnowledgeBase.tsx (前端输入框)
  → api/knowledge.ts  POST /api/knowledge/ask {query}
  → KnowledgeController.java (@RequestParam, RestTemplate 转发)
  → rag_main.py  POST /api/knowledge/ask
  → generator.py generate_answer(query)
      ├─ retriever.py retrieve_semantic()
      │    ├─ embedder.py  BGE 把 query 变成 512 维向量
      │    └─ store.py  pgvector: SELECT ... ORDER BY embedding <=> :vec
      ├─ generator.py _filter_relevant()  阈值0.60过滤
      └─ llm/client.py chat()  DeepSeek 生成答案+引用
  ← 返回 {answer, sources:[{title,page,score}]}
  → KnowledgeBase.tsx 渲染答案和引用来源
```

### Text-to-SQL 链路
```
NlQuery.tsx 输入"各科室多少人"
  → AnalyticsController.java 代理
  → rag_main.py /api/analytics/query
  → engine.py generate_sql_with_llm()  DeepSeek 生成 SELECT
  → engine.py validate_sql()  三层校验
      ├─ 只允许 SELECT
      ├─ 表白名单 20 张表
      └─ 敏感字段 id_card/phone 拦截
  → hospital_ro 只读账户执行（写操作被 PG 拒绝）
  ← 返回 {sql, columns, rows}
```

---

## 四、关键技术原理（结合本项目代码）

### 4.1 Embedding / BGE / 向量
- **是什么**：把文字变成 512 个数字的向量，语义相近的句子向量距离近。
- **本项目**：`embedder.py` 用 `BAAI/bge-small-zh-v1.5`（512维，CPU 能跑）。
- **为什么用中文模型**：`bge-small-zh` 是中文优化的，比通用模型对"挂号""医保"这类医疗词更准。
- **余弦距离 `<=>`**：pgvector 里 `embedding <=> :query_vec` 就是算两条向量的余弦相似度，越小越相似。

### 4.2 BM25（关键词检索）
- **是什么**：传统的关键词匹配算法，词出现越多越相关，但不理解语义。
- **本项目**：`retriever.py` 对中文做 2-gram 切分（"门诊挂号"切成"门诊""诊挂""挂号"），让中文也能关键词匹配。
- **局限**：问"怎么缴费"它匹配不到"收费"（同义词不懂）——所以要向量检索补。

### 4.3 RRF（混合检索融合）
- **问题**：BM25 和向量的分数无法直接比（一个 0-20，一个 0-1）。
- **RRF 解法**：不看分数，只看排名：`score = Σ 1/(k+rank)`。两路都排前几名的文档得分高。
- **本项目实测**：39 条评估集里，纯 BGE 语义 Recall@5=1.0 反而最好，所以默认用语义检索，RRF 保留作对比——**不要假设混合一定最优，用数据说话**。

### 4.4 pgvector / HNSW
- **pgvector**：PostgreSQL 的向量扩展，让 PG 能存向量并算距离。
- **HNSW**：一种向量索引（近似最近邻），设计目标是在大规模向量检索时降低延迟。
- **本项目诚实点**：当前只有 102 个 chunks，尚未实测出 HNSW 相对顺序扫描的加速收益，索引建了但**没宣称已验证加速**。

### 4.5 SQL 安全校验（重点）
三层防护：
1. **应用层** `validate_sql()`：只允许 SELECT、表名必须在白名单、拦截 DELETE/DROP/多语句/危险函数 `pg_sleep`。
2. **数据库层** `hospital_ro` 只读账户：即使应用被绕过，PG 也拒绝写。
3. **Prompt 层**：告诉 LLM"只返回 SELECT SQL"。
- **真实踩坑**：`EXTRACT(YEAR FROM AGE(...))` 里的 `FROM` 被正则误抓成表名，导致"平均年龄"查询被误拦——这个 bug 真实发生过，面试可以讲"我怎么定位和修复的"。

### 4.6 JWT / RBAC
- **JWT**：登录后服务器签发一个 token（含 uid/role/exp），之后请求带这个 token，服务器不存 session（无状态）。
- **本项目**：`JwtTokenProvider` 用 HS256 签名，密钥必须从环境变量 `JWT_SECRET` 注入，缺失直接拒启动（fail-fast）。
- **RBAC**：根据 role（ADMIN/DOCTOR）控制能访问哪些菜单和接口。

### 4.7 智能体意图路由
- **本项目**：`supervisor_agent.py` 用 LLM 判断用户问题该走 RAG 还是 Text-to-SQL，诊断类问题自动标记"需人工确认"。
- **诚实定位**：这是"轻量状态机 + LLM 路由"，**不是完整 LangGraph 多智能体框架**，别在面试夸大。

---

## 五、50 道高频面试题（结合真实代码）

### RAG / 检索（1-12）
1. **你的 RAG 用什么向量模型？为什么是 512 维？**
   答：`BAAI/bge-small-zh-v1.5`，输出 512 维。中文优化、CPU 可跑，适合医院制度文档这种短文本。
2. **BM25 和向量检索各有什么优缺点？**
   答：BM25 精准匹配关键词但不懂同义；向量懂语义但可能召回语义相关却不精确的。所以做混合。
3. **RRF 是什么？为什么用它融合？**
   答：Reciprocal Rank Fusion，只看排名不看分数，解决两路分数不可比的问题。
4. **你的检索评估指标怎么算的？**
   答：Recall@K（期望文档是否进前K）、MRR（期望文档排名倒数的平均）。39 条评估集，34 有答案 + 5 无答案。
5. **无答案问题你怎么拒答的？**
   答：双层门控。检索层余弦相似度阈值 0.60 过滤；生成层 prompt 要求"资料不足就说无法回答"。实测 5/5 拒答对。
6. **误拒率多少？**
   答：诚实说——在 5 条有答案问题抽样里有 2 条被阈值误拒（误拒率 2/5=40%），这是小样本，反映阈值调高后 precision/recall 的权衡。
7. **pgvector 和内存索引（如 FAISS）比有什么好处？**
   答：持久化（重启不丢）、和业务数据同库可做元数据过滤、不用额外维护向量服务。
8. **HNSW 索引你用了吗？加速了吗？**
   答：建了，但当前 102 chunks 数据量小，未实测出加速收益，我没宣称已验证加速。
9. **分块（chunking）多大？为什么？**
   答：约 400 字一块。太大向量语义杂，太小上下文不全。
10. **引用来源怎么实现的？**
    答：检索时带 title/page/heading 元数据，生成时按 [资料1][资料2] 编号引用，前端展示。
11. **怎么防止提示词注入？**
    答：用户问题和检索资料分开拼 prompt，LLM 只基于检索资料回答，不把用户输入当指令执行。
12. **embedding 模型首次加载慢怎么处理？**
    答：35 秒加载，用 hf-mirror.com 镜像解决国内直连慢，常驻内存避免重复加载。

### Text-to-SQL（13-22）
13. **你的 SQL 安全怎么保证？**
    答：三层：应用层 SELECT-only + 表白名单 + 敏感字段拦截；数据库只读账户；prompt 限定。
14. **只读账户怎么做的？**
    答：建 `hospital_ro` 用户只授 SELECT，实测 INSERT/UPDATE/DROP 被 PG 拒绝。
15. **30 条测试 SQL 成功率多少？**
    答：100% 能执行——但强调这是"执行成功率"，**不等同查询结果正确率**。
16. **遇到过什么 bug？**
    答：`EXTRACT(YEAR FROM AGE())` 的 FROM 被正则误抓成表名，导致正确 SQL 被误拦。我加正则先剥离函数内 FROM 修复。
17. **怎么防止 LLM 生成危险 SQL？**
    答：校验器拦截 DELETE/DROP/多语句/pg_sleep，且只从表白名单里选表。
18. **查询超时和行数限制？**
    答：自动加 LIMIT 500，避免全表拖垮库。
19. **schema 怎么告诉 LLM？**
    答：把表结构（表名+字段+中文注释）拼成 prompt 上下文，让 LLM 知道有哪些表。
20. **生成错了怎么办？**
    答：有一次自动修复机会——把错误信息反馈给 LLM 让它改一次。
21. **为什么用 PG 不用业务库直接查？**
    答：评估用独立库 hospital_eval，避免污染真实业务数据，且只读账户权限隔离。
22. **前端怎么展示结果？**
    答：后端返回 columns + rows，前端用表格渲染，记录查询历史。

### 数据治理（23-28）
23. **你的质量规则有哪几类？**
    答：完整性（非空）、唯一性（主键不重复）、有效性（范围）、一致性（跨表）。
24. **怎么验证规则有效？**
    答：用合成数据植入已知问题（5 个电话缺失、2 个年龄异常），测检出率 100%。
25. **脱敏怎么做的？**
    答：姓名"钱燕"→"钱*"，电话"13900000009"→"139****0009"，展示前 maskValue。
26. **扫描性能？**
    答：JdbcTemplate 只读扫描 63 行 3.8ms，质量评分 60.3/100。
27. **为什么不用 name 做患者唯一性？**
    答：同名是常事，要用患者编号这种业务主键。这是真实设计考量。
28. **治理引擎用什么实现？**
    答：Java DataQualityService，JdbcTemplate 动态拼规则表达式（NOT_NULL/RANGE/REGEX）。

### 认证 / 安全（29-35）
29. **JWT 怎么存密钥的？**
    答：从环境变量 JWT_SECRET 读，缺失或小于32字符直接拒启动（fail-fast），不硬编码。
30. **为什么不用内存 token？**
    答：内存 token 服务重启就失效，JWT 无状态自带过期时间，更适合分布式。
31. **103 项测试升级 JWT 后通过吗？**
    答：103/103 全通过，零回归。
32. **怎么测 token 过期？**
    答：payload 有 exp 字段，解析时 JWT 库自动校验过期。
33. **RBAC 怎么控制接口权限？**
    答：拦截器读 token 里的 role，按角色放行对应菜单和接口。
34. **测试用的 JWT 密钥哪来的？**
    答：Maven surefire 注入测试专用密钥，只影响 mvn test，不进生产配置。
35. **怎么防止密钥进 Git？**
    答：.env 在 .gitignore 里，提供 .env.example 占位符，提交前扫描历史。

### 智能体 / 架构（36-42）
36. **你的智能体怎么路由工具的？**
    答：LLM 判断问题类型——制度类走 RAG，统计类走 Text-to-SQL，诊断类标记人工确认。
37. **为什么不直接上 LangGraph？**
    答：项目约束不盲目引入框架，用轻量状态机实现核心路由能力，够演示且不增加复杂度。
38. **医疗安全怎么保障？**
    答：涉及"诊断/用药"的问题自动标记 need_human_confirmation，不自动给医疗建议。
39. **执行轨迹（trace）有什么用？**
    答：记录每一步（安全检查→意图路由→工具执行），方便排查和审计。
40. **前端后端怎么拆分的？**
    答：React 管 UI，Spring Boot 管业务+认证+代理，Python 管 AI，PG 管数据。
41. **Python 服务挂了影响业务吗？**
    答：不影响。业务接口不依赖 Python，只有 AI 功能降级。
42. **怎么控制 LLM API 成本？**
    答：统一客户端统计 Token、设超时和 2 次重试、检索评估不调 LLM 只跑检索。

### 工程 / 部署（43-50）
43. **本地怎么启动？**
    答：先起 PG，再起 Python(8002)、后端(8080)、前端(5173)，详细步骤在 README。
44. **环境变量怎么管理？**
    答：密码/Key 全在 .env（gitignore），代码读环境变量，提供 .env.example。
45. **为什么用 H2 默认库？**
    答：免安装方便演示，dev profile 才切 PG，降低运行门槛。
46. **Docker 部署做了吗？**
    答：诚实说没实际运行验证 docker-compose，保留但不宣称通过。
47. **怎么做回归测试？**
    答：mvn test 跑 103 项，升级后必须全过才提交。
48. **最大的技术挑战是什么？**
    答：RAG 拒答和误拒的权衡——阈值调高了误伤有答案，调低了漏放无关问题，最终在 dev_set 上调，eval_set 不反复调。
49. **这个项目你最大的收获？**
    答：学会用真实数据评估 AI 效果（Recall@K/MRR），而不是"能跑就算完成"；安全意识（只读账户、密钥管理）。
50. **如果重做你会改进什么？**
    答：上真实万级文档验证 HNSW 加速、补全操作审计日志、用真实浏览器截图。

---

## 六、3 分钟项目介绍（面试口述稿）

"我做了一个智慧医院 AI 平台。传统医院系统能管业务但没有 AI 能力，我在原有 HIS 基础上加了三个 AI 模块：

第一是 RAG 知识库问答。把医院制度文档用 BGE 中文模型转向量存进 pgvector，医务人员自然语言提问，系统从知识库检索相关片段，用 DeepSeek 生成带来源引用的答案。我做了 39 条评估集，实测 Recall@5 达到 1.0，并且实现了无答案问题的拒答门控。

第二是 Text-to-SQL。业务人员说自然语言，LLM 生成 SQL，经过三层安全校验——应用层白名单、数据库只读账户、prompt 限定，再用只读账户执行。30 条测试执行成功率 100%。

第三是数据治理。用 Java 规则引擎自动扫描数据质量问题，植入测试数据测检出率。

整个项目前后端分离：React + Spring Boot + Python FastAPI + PostgreSQL，认证从内存 token 升级到 JWT，103 项基线测试零回归。我最大的体会是，AI 功能不能只看能跑，要用真实指标评估，安全和密钥管理贯穿始终。"

---

## 七、5 分钟演示流程

1. （30s）打开登录页，admin/123456 登录，展示 IOC 驾驶舱
2. （1min）知识库页面：展示文档列表，问"挂号时间"，展示带来源引用的答案
3. （1min）智能数据分析页：问"多少患者"，展示自动生成的 SQL 和表格结果
4. （1min）故意问危险问题，展示安全拦截
5. （1min）数据治理页：展示质量评分和脱敏结果
6. （30s）展示评估指标：Recall@K、MRR、Token 统计

---

## 八、常见故障排查

| 现象 | 排查 |
|---|---|
| 后端起不来 | 报 JWT_SECRET 未配置 → 设环境变量 |
| AI 服务 8002 没起 | 检查 rag_main.py 有无 `__main__` 块、venv310 路径 |
| RAG 查不到 | 检查 .env 的 RAG_PG_PASSWORD、PG 是否运行 |
| SQL 被拦 | 看错误信息是表白名单还是敏感字段，检查 SQL |
| 前端 5173 空白 | npm install 依赖、看 console 报错 |
| BGE 加载慢 | 设 HF_ENDPOINT=https://hf-mirror.com 镜像 |

---

## 九、14 天学习计划

- **Day1-2**：跑通四个服务，能本地启动，看懂架构图
- **Day3-4**：读 JwtTokenProvider + KnowledgeController，搞懂认证和代理
- **Day5-6**：读 retriever.py + store.py，手写一个最简单的向量检索
- **Day7**：读 generator.py，理解双层门控，调一次阈值看效果变化
- **Day8-9**：读 engine.py，手写 SQL 校验器，测几条危险 SQL
- **Day10**：读 supervisor_agent.py，理解意图路由
- **Day11**：读 DataQualityService.java，跑一次质量扫描
- **Day12**：重做一遍评估脚本，手算一次 Recall@K
- **Day13**：背 50 道面试题，对着代码讲
- **Day14**：完整演示一遍项目，录音回听

---

## 十、动手练习任务（巩固）

1. 给 RAG 加一个新文档（自己写一份制度 md），重新索引并提问验证
2. 改 `SEMANTIC_RELEVANCE_THRESHOLD` 从 0.60 调到 0.50，观察拒答率和误拒率变化
3. 给 Text-to-SQL 加一张新表进白名单，测试能否查到
4. 给智能体加一个新工具（如 ECG 推理），注册到 TOOLS 表
5. 写一条新的 SQL 安全测试用例（如 CTE 子查询），验证校验器不误判
