# 数据库设计文档（Phase 1）

> 数据库：PostgreSQL 15（dev profile）；本地快速运行可用内嵌 H2（ddl-auto=update + 种子数据）。

## 1. ER 关系

```
department 1 ── * doctor 1 ── * schedule 1 ── * appointment * ── 1 patient
```

- 一个科室有多名医生；一名医生属于一个科室。
- 一名医生有多条排班（号源）；一条排班可被多个预约占用（按 quota 控制）。
- 一个预约关联一名患者、一条排班（医生/科室随排班确定）。

## 2. 表结构

### 2.1 patient（患者）
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK | 主键 |
| name | VARCHAR(64) | 姓名 |
| gender | SMALLINT | 性别 1男 2女 |
| id_card | VARCHAR(18) | 身份证号（脱敏存储） |
| phone | VARCHAR(20) | 手机号 |
| birth_date | DATE | 出生日期 |
| address | VARCHAR(255) | 地址 |
| created_at | TIMESTAMP | 建档时间 |

### 2.2 department（科室）
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK | 主键 |
| code | VARCHAR(32) UQ | 科室编码 |
| name | VARCHAR(64) | 科室名称 |
| category | VARCHAR(32) | 分类（内科/外科/医技…） |
| location | VARCHAR(128) | 位置 |
| intro | VARCHAR(512) | 简介 |
| status | SMALLINT | 状态 1启用 0停用 |

### 2.3 doctor（医生）
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK | 主键 |
| dept_id | BIGINT FK | 所属科室 |
| name | VARCHAR(64) | 姓名 |
| title | VARCHAR(32) | 职称（主任医师/副主任医师/主治/住院） |
| gender | SMALLINT | 性别 |
| intro | VARCHAR(512) | 简介 |
| status | SMALLINT | 状态 |

### 2.4 schedule（排班/号源）
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK | 主键 |
| doctor_id | BIGINT FK | 医生 |
| dept_id | BIGINT FK | 科室（冗余便于查询） |
| visit_date | DATE | 就诊日期 |
| time_slot | VARCHAR(16) | 时段 MORNING/AFTERNOON |
| total_quota | INT | 总号源 |
| booked_count | INT | 已约数 |
| fee | DECIMAL(10,2) | 挂号费 |
| status | SMALLINT | 状态 1可约 0停约 |

### 2.5 appointment（预约/挂号）
| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK | 主键 |
| appointment_no | VARCHAR(32) UQ | 预约号 |
| patient_id | BIGINT FK | 患者 |
| schedule_id | BIGINT FK | 排班 |
| doctor_id | BIGINT FK | 医生 |
| dept_id | BIGINT FK | 科室 |
| visit_date | DATE | 就诊日期 |
| time_slot | VARCHAR(16) | 时段 |
| seq_no | INT | 就诊序号 |
| status | SMALLINT | 1已约 2已就诊 3已取消 4爽约 |
| fee | DECIMAL(10,2) | 费用 |
| pay_status | SMALLINT | 0未付 1已付 |
| created_at | TIMESTAMP | 创建时间 |

## 3. 后续阶段表（预留）

- EMR：`emr_record`、`emr_section`、`emr_template`、`icd_diagnosis`
- 住院：`inpatient_admission`、`bed`、`medical_order`、`nursing_record`
- 药品：`drug`、`drug_stock`、`prescription`、`prescription_item`
- 医技：`lab_request`、`lab_result`、`image_study`、`ecg_report`
- 系统：`sys_user`、`sys_role`、`sys_permission`、`audit_log`
