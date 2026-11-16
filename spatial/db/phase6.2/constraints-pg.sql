-- 阶段 6.2B：急诊留观床位约束（PostgreSQL 参考脚本）
-- 警告：
--   1. 只允许在独立、可丢弃、名称在白名单内的一次性测试库执行；
--   2. 严禁连接或修改现有 hospital 开发库；
--   3. 实际执行者是 DatabaseConstraintInitializer（mode=apply，且通过库名白名单校验），
--      本脚本仅用于 DBA 审阅，不参与应用启动流程；
--   4. PostgreSQL 的 DDL 支持事务，但本脚本不声明“多条 DDL 一定整体回滚”，请按需手工分步执行。

-- 1. 唯一约束（4）
ALTER TABLE emergency_observation ADD CONSTRAINT uk_obs_active_bed UNIQUE (active_bed_id);
ALTER TABLE emergency_observation ADD CONSTRAINT uk_obs_active_visit UNIQUE (active_visit_id);
ALTER TABLE emergency_bed ADD CONSTRAINT uk_emergency_bed_bed_no UNIQUE (bed_no);
ALTER TABLE emergency_bed ADD CONSTRAINT uk_emergency_bed_scene_bed UNIQUE (scene_bed_id);

-- 2. 外键（3）
ALTER TABLE emergency_observation ADD CONSTRAINT fk_obs_bed
    FOREIGN KEY (bed_id) REFERENCES emergency_bed (id) ON DELETE RESTRICT;
ALTER TABLE emergency_bed_status_log ADD CONSTRAINT fk_log_bed
    FOREIGN KEY (bed_id) REFERENCES emergency_bed (id) ON DELETE RESTRICT;
ALTER TABLE emergency_bed_status_log ADD CONSTRAINT fk_log_observation
    FOREIGN KEY (observation_id) REFERENCES emergency_observation (id) ON DELETE RESTRICT;

-- 3. 索引（2）
CREATE INDEX IF NOT EXISTS idx_obs_bed_status ON emergency_observation (bed_id, status);
CREATE INDEX IF NOT EXISTS idx_bed_log_bed_changed ON emergency_bed_status_log (bed_id, changed_at);

-- 4. CHECK（1）：A/B/C 三形态，禁止 UNKNOWN 绕过
ALTER TABLE emergency_observation ADD CONSTRAINT ck_obs_active_consistency CHECK (
    (bed_id IS NULL AND active_bed_id IS NULL AND active_visit_id IS NULL)
    OR
    (bed_id IS NOT NULL
        AND visit_id IS NOT NULL
        AND status IS NOT NULL
        AND status = 'OBSERVING'
        AND discharge_time IS NULL
        AND active_bed_id IS NOT NULL
        AND active_visit_id IS NOT NULL
        AND active_bed_id = bed_id
        AND active_visit_id = visit_id)
    OR
    (bed_id IS NOT NULL
        AND visit_id IS NOT NULL
        AND status IS NOT NULL
        AND status IN ('DISCHARGED', 'ADMITTED')
        AND discharge_time IS NOT NULL
        AND active_bed_id IS NULL
        AND active_visit_id IS NULL)
);
