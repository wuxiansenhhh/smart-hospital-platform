package com.hospital.phase62;

import com.hospital.init.DatabaseConstraintInitializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2B：约束初始化器的幂等性与模式行为（H2）。
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DatabaseConstraintInitializerTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("apply 连续执行两次：约束数量不变，且 CHECK 只存在一份")
    void applyIsIdempotent() {
        int before = countConstraints();

        runInitializer("apply");
        int afterFirst = countConstraints();
        runInitializer("apply");
        int afterSecond = countConstraints();

        assertTrue(afterFirst > before, "首次 apply 应新增约束，before=" + before + ", after=" + afterFirst);
        assertEquals(afterFirst, afterSecond, "第二次 apply 不得重复创建约束");

        Integer activeBedUnique = jdbcTemplate.queryForObject(
                "select count(*) from information_schema.table_constraints tc"
                        + " join information_schema.key_column_usage kcu"
                        + "   on tc.constraint_name = kcu.constraint_name"
                        + "  and tc.constraint_schema = kcu.constraint_schema"
                        + " where tc.constraint_type = 'UNIQUE'"
                        + "   and lower(tc.table_name) = 'emergency_observation'"
                        + "   and lower(kcu.column_name) = 'active_bed_id'", Integer.class);
        assertTrue(activeBedUnique != null && activeBedUnique >= 1,
                "active_bed_id 必须存在真实唯一约束，实际=" + activeBedUnique);

        Integer checkCount = jdbcTemplate.queryForObject(
                "select count(*) from information_schema.check_constraints"
                        + " where lower(check_clause) like '%active_bed_id%'", Integer.class);
        assertEquals(1, checkCount, "CHECK 约束应只存在一份，实际=" + checkCount);
    }

    @Test
    @DisplayName("verify 模式：约束已存在时自检通过")
    void verifyPassesAfterApply() {
        runInitializer("apply");
        runInitializer("verify");
    }

    @Test
    @DisplayName("off 模式：不做任何结构变更，也不报错")
    void offDoesNothing() {
        int before = countConstraints();
        runInitializer("off");
        assertEquals(before, countConstraints(), "off 模式不得创建任何约束");
    }

    // 独立 PostgreSQL 测试库不存在，PG 侧 apply / 翻负向验证均未执行（NOT RUN）。

    private int countConstraints() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from information_schema.table_constraints"
                        + " where lower(table_name) in ('emergency_bed', 'emergency_bed_status_log',"
                        + " 'emergency_observation')", Integer.class);
        return count == null ? 0 : count;
    }

    private void runInitializer(String mode) {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("app.db.constraints.mode", mode);
        env.setProperty("app.db.constraints.allowed-databases", "hospital_phase62_test");
        new DatabaseConstraintInitializer(dataSource, env).run();
    }
}
