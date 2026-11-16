-- 阶段 6.2B：PostgreSQL 回滚脚本（仅用于白名单一次性测试库）
-- 顺序：CHECK -> 3 外键 -> 4 唯一约束 -> 2 索引 -> 4 新增列 -> 2 张新表
-- 保留 emergency_observation.bed_no 与全部历史数据，不删除既有表。

ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS ck_obs_active_consistency;

ALTER TABLE emergency_bed_status_log DROP CONSTRAINT IF EXISTS fk_log_observation;
ALTER TABLE emergency_bed_status_log DROP CONSTRAINT IF EXISTS fk_log_bed;
ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS fk_obs_bed;

ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS uk_obs_active_visit;
ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS uk_obs_active_bed;
ALTER TABLE emergency_bed DROP CONSTRAINT IF EXISTS uk_emergency_bed_scene_bed;
ALTER TABLE emergency_bed DROP CONSTRAINT IF EXISTS uk_emergency_bed_bed_no;

DROP INDEX IF EXISTS idx_bed_log_bed_changed;
DROP INDEX IF EXISTS idx_obs_bed_status;

ALTER TABLE emergency_observation DROP COLUMN IF EXISTS demo_data;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS active_visit_id;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS active_bed_id;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS bed_id;

DROP TABLE IF EXISTS emergency_bed_status_log;
DROP TABLE IF EXISTS emergency_bed;
