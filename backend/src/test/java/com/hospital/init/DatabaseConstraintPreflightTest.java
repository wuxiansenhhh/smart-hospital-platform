package com.hospital.init;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2B：PostgreSQL 连接前白名单预检。
 *
 * <p>纯 Environment 级测试：不创建 DataSource、不建立任何 JDBC 连接。
 * 预检由 EnvironmentPostProcessor 执行，时机早于 Bean 创建。</p>
 */
class DatabaseConstraintPreflightTest {

    private final DatabaseConstraintPreflight preflight = new DatabaseConstraintPreflight();

    @Test
    @DisplayName("mode=apply 且目标为 hospital -> 启动前拒绝")
    void rejectsHospitalBeforeConnection() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> preflight.postProcessEnvironment(env("apply", "jdbc:postgresql://localhost:5432/hospital",
                        "hospital_phase62_test,hospital_phase62_ci"), null));
        assertTrue(error.getMessage().contains("hospital"), "拒绝信息应包含数据库名，实际=" + error.getMessage());
        assertTrue(error.getMessage().contains("建立 JDBC 连接之前"), "应明确拒绝发生在连接之前");
    }

    @Test
    @DisplayName("mode=verify 且目标为 hospital -> 同样拒绝")
    void rejectsHospitalInVerifyMode() {
        assertThrows(IllegalStateException.class, () -> preflight.postProcessEnvironment(
                env("verify", "jdbc:postgresql://localhost:5432/hospital", "hospital_phase62_test"), null));
    }

    @Test
    @DisplayName("白名单内的测试库 -> 放行进入后续流程")
    void allowsWhitelistedDatabases() {
        preflight.postProcessEnvironment(env("apply",
                "jdbc:postgresql://localhost:5432/hospital_phase62_test", "hospital_phase62_test"), null);
        preflight.postProcessEnvironment(env("apply",
                "jdbc:postgresql://db:5432/hospital_phase62_ci?sslmode=disable", "hospital_phase62_ci"), null);
    }

    @Test
    @DisplayName("空数据库名 / 空白名单 -> 拒绝")
    void rejectsEmptyDatabaseOrWhitelist() {
        assertThrows(IllegalStateException.class, () -> preflight.postProcessEnvironment(
                env("apply", "jdbc:postgresql://localhost:5432/", "hospital_phase62_test"), null));
        assertThrows(IllegalStateException.class, () -> preflight.postProcessEnvironment(
                env("apply", "jdbc:postgresql://localhost:5432/hospital_phase62_test", ""), null));
    }

    @Test
    @DisplayName("mode=off 且目标为 hospital -> 仍然启动前拒绝（mode 不关闭连接白名单）")
    void rejectsHospitalInOffMode() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> preflight.postProcessEnvironment(env("off", "jdbc:postgresql://localhost:5432/hospital",
                        "hospital_phase62_test,hospital_phase62_ci"), null));
        assertTrue(error.getMessage().contains("database=hospital"), "拒绝信息应包含数据库名，实际=" + error.getMessage());
        assertTrue(error.getMessage().contains("建立 JDBC 连接之前"), "应明确拒绝发生在连接之前");
    }

    @Test
    @DisplayName("mode=off 且目标为白名单测试库 -> 放行连接（但不执行约束 DDL）")
    void allowsWhitelistedDatabaseInOffMode() {
        preflight.postProcessEnvironment(env("off",
                "jdbc:postgresql://localhost:5432/hospital_phase62_test", "hospital_phase62_test"), null);
    }

    @Test
    @DisplayName("mode=off 且库名为空 -> 拒绝")
    void rejectsEmptyDatabaseInOffMode() {
        assertThrows(IllegalStateException.class, () -> preflight.postProcessEnvironment(
                env("off", "jdbc:postgresql://localhost:5432/", "hospital_phase62_test"), null));
    }

    @Test
    @DisplayName("H2 内存库：apply 与 off 均放行")
    void allowsH2InAnyMode() {
        preflight.postProcessEnvironment(env("apply", "jdbc:h2:mem:hospital", ""), null);
        preflight.postProcessEnvironment(env("off", "jdbc:h2:mem:hospital", ""), null);
    }

    @Test
    @DisplayName("JDBC URL 解析：连接串形式的数据库名")
    void resolvesDatabaseFromUrl() {
        assertEquals("hospital", DatabaseConstraintPreflight.resolveDatabase(
                "jdbc:postgresql://localhost:5432/hospital"));
        assertEquals("hospital_phase62_test", DatabaseConstraintPreflight.resolveDatabase(
                "jdbc:postgresql://localhost/hospital_phase62_test?user=x"));
        assertEquals("hospital_phase62_ci", DatabaseConstraintPreflight.resolveDatabase(
                "jdbc:postgresql:hospital_phase62_ci"));
        assertNull(DatabaseConstraintPreflight.resolveDatabase("jdbc:postgresql://localhost:5432/"));
        assertNull(DatabaseConstraintPreflight.resolveDatabase("jdbc:h2:mem:hospital"));
    }

    // ------------------------------------------------ 6.2C demo profile 组合守卫

    @Test
    @DisplayName("demo 单独启用且开关 true -> 放行")
    void allowsDemoProfileAlone() {
        preflight.postProcessEnvironment(demoEnv(true, "demo"), null);
    }

    @Test
    @DisplayName("demo+dev 且开关 true -> 启动前拒绝")
    void rejectsDemoWithDev() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> preflight.postProcessEnvironment(demoEnv(true, "demo", "dev"), null));
        assertTrue(error.getMessage().contains("demo+dev"), "实际=" + error.getMessage());
        assertTrue(error.getMessage().contains("Context refresh"), "必须声明拒绝发生在 refresh 之前");
    }

    @Test
    @DisplayName("demo+prod 且开关 true -> 启动前拒绝")
    void rejectsDemoWithProd() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> preflight.postProcessEnvironment(demoEnv(true, "demo", "prod"), null));
        assertTrue(error.getMessage().contains("demo+prod"), "实际=" + error.getMessage());
    }

    @Test
    @DisplayName("demo+dev 但开关 false -> 放行（不加载演示数据）")
    void allowsDemoWithDevWhenDisabled() {
        preflight.postProcessEnvironment(demoEnv(false, "demo", "dev"), null);
    }

    @Test
    @DisplayName("profile 通过 spring.profiles.active 声明时同样生效")
    void rejectsProfilesDeclaredByProperty() {
        MockEnvironment environment = demoEnv(true);
        environment.setProperty("spring.profiles.active", "demo,prod");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> preflight.postProcessEnvironment(environment, null));
        assertTrue(error.getMessage().contains("demo+prod"), "实际=" + error.getMessage());
    }

    private MockEnvironment env(String mode, String url, String allowed) {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.db.constraints.mode", mode);
        environment.setProperty("spring.datasource.url", url);
        environment.setProperty("app.db.constraints.allowed-databases", allowed);
        return environment;
    }

    private MockEnvironment demoEnv(boolean enabled, String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("spring.datasource.url", "jdbc:h2:mem:demo-guard");
        environment.setProperty("app.demo-data.enabled", String.valueOf(enabled));
        environment.setActiveProfiles(profiles);
        return environment;
    }
}
