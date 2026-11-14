# API 设计文档（Phase 1）

> 基础地址：后端 `http://localhost:8080`；AI 服务 `http://localhost:8000`
> 统一响应：`{ "code": 0, "message": "ok", "data": <T> }`，分页 `data` 为 `{ list, total, page, size }`
> Swagger：`http://localhost:8080/swagger-ui.html`

## 1. 预约挂号（核心业务）

### 科室列表
`GET /api/departments?status=1`
- 响应 data：`Department[]` `{ id, code, name, category, location, intro, status }`

### 医生列表（按科室）
`GET /api/doctors?deptId={id}`
- 响应 data：`Doctor[]` `{ id, deptId, deptName, name, title, gender, intro, status }`

### 号源排班（按医生 + 日期范围）
`GET /api/schedules?doctorId={id}&fromDate={yyyy-MM-dd}&toDate={yyyy-MM-dd}`
- 响应 data：`Schedule[]` `{ id, doctorId, doctorName, deptId, visitDate, timeSlot, totalQuota, bookedCount, available, fee, status }`

### 患者建档 / 查询
`POST /api/patients`  body：`{ name, gender, idCard, phone, birthDate?, address? }`
- 幂等：身份证号已存在则返回既有患者
- 响应 data：`Patient` `{ id, name, gender, idCard(masked), phone(masked), birthDate, address }`

`GET /api/patients/{id}`  → `Patient`

### 创建预约（挂号）
`POST /api/appointments`  body：`{ patientId, scheduleId }`
- 校验：号源未满、患者存在、未重复挂号
- 生成 `appointmentNo`、`seqNo`、扣减号源
- 响应 data：`Appointment` `{ id, appointmentNo, patientId, patientName, scheduleId, doctorId, doctorName, deptId, deptName, visitDate, timeSlot, seqNo, status, fee, payStatus, createdAt }`

### 查询预约
`GET /api/appointments/{id}`  → `Appointment`
`GET /api/appointments?patientId={id}`  → `Appointment[]`

### 取消预约
`POST /api/appointments/{id}/cancel`
- 仅「已约」可取消，回退号源
- 响应 data：`{ success: true }`

## 2. AI 服务（Mock 桩）

### 智能诊断辅助
`POST /ai/diagnosis`  body：`{ patientId?, chiefComplaint, vitals?: {...}, examFindings? }`
- 响应：`{ requestId, top3: [{ diagnosis, icd10, probability, evidence[] }], disclaimer }`

### 病历质控
`POST /ai/emr-qc`  body：`{ emrText, recordType }`
- 响应：`{ requestId, issues: [{ type: COMPLETENESS|TERMINOLOGY|LOGIC, severity, field, message, suggestion? }], score }`

### 风险预警
`POST /ai/risk-warning`  body：`{ patientId, context: { type: VTE|POSTOP|SEPSIS, factors: {...} } }`
- 响应：`{ requestId, riskLevel: LOW|MEDIUM|HIGH, score, recommendations[] }`

## 3. 后续阶段接口（预留）

- 鉴权：`POST /auth/login` → JWT；`GET /auth/me`
- 门诊工作站：`/api/outpatient/encounters`、`/api/prescriptions`
- EMR：`/api/emr/records`、`/api/emr/templates`
- 住院：`/api/inpatient/admissions`、`/api/beds`、`/api/orders`
- 医技：`/api/lab/requests`、`/api/pacs/studies`
