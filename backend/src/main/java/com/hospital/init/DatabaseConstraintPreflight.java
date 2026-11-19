package com.hospital.init;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 启动前环境守卫（{@code EnvironmentPostProcessor}）。
 *
 * <p>执行时机：配置文件已加载、Profile 已解析，但 <b>DataSource、Hibernate、Repository、
 * 任何 CommandLineRunner（含 DataSeeder @Order(1) 与约束初始化器 @Order(0)）都尚未创建</b>，
 * 因此拒绝发生在任何 JDBC 连接建立与任何数据写入之前。</p>
 *
 * <p>职责一：6.2 PostgreSQL 连接前白名单守卫。mode 只控制约束初始化器是否执行
 * DDL / verify，不控制是否允许连接某个 PostgreSQL 数据库。因此即使 mode=off，
 * 目标库不在白名单时仍会在连接前拒绝。</p>
 *
 * <p>职责二：6.2C demo Profile 组合守卫。demo 与 dev/prod 同时激活且
 * {@code app.demo-data.enabled=true} 时，在 Spring Context refresh 之前拒绝启动，
 * 避免演示数据被写入真实开发库 / 生产库。</p>
 */
public class DatabaseConstraintPreflight implements EnvironmentPostProcessor, Ordered {

    private static final String KEY_ALLOWED = DatabaseConstraintInitializer.KEY_ALLOWED;
    private static final String KEY_URL = "spring.datasource.url";
    private static final String KEY_DEMO_ENABLED = "app.demo-data.enabled";
    private static final String PG_PREFIX = "jdbc:postgresql:";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        guardDemoProfileCombination(environment);
        guardPostgresWhitelist(environment);
    }

    /**
     * demo profile 与 dev/prod 互斥：开启演示数据时不允许连接真实环境。
     *
     * <p>该检查必须在 EnvironmentPostProcessor 阶段完成，不能只依赖
     * {@code EmergencyBedDemoSeeder.run()}：后者执行时 DataSeeder @Order(1)
     * 与约束初始化器 @Order(0) 可能已经写入数据。</p>
     */
    private void guardDemoProfileCombination(ConfigurableEnvironment environment) {
        if (!isDemoDataEnabled(environment)) {
            return;
        }
        if (!isProfileActive(environment, "demo")) {
            return;
        }
        boolean dev = isProfileActive(environment, "dev");
        boolean prod = isProfileActive(environment, "prod");
        if (!dev && !prod) {
            return;
        }
        throw new IllegalStateException("[6.2C 预检] 拒绝启动：Profile 组合 demo+"
                + (dev ? "dev" : "prod")
                + " 与 " + KEY_DEMO_ENABLED + "=true 互斥。"
                + "演示数据只允许写入独立 demo 环境；该检查发生在 Spring Context refresh、"
                + "任何 JDBC 连接、任何 DDL 与任何 CommandLineRunner 之前。");
    }

    private boolean isDemoDataEnabled(ConfigurableEnvironment environment) {
        return Boolean.parseBoolean(environment.getProperty(KEY_DEMO_ENABLED, "false").trim());
    }

    /** 同时读取已解析的 active profiles 与配置项，兼容命令行 / 配置文件声明方式。 */
    static boolean isProfileActive(ConfigurableEnvironment environment, String profile) {
        List<String> candidates = new ArrayList<String>(Arrays.asList(environment.getActiveProfiles()));
        candidates.addAll(splitCsv(environment.getProperty("spring.profiles.active", "")));
        candidates.addAll(splitCsv(environment.getProperty("spring.profiles.include", "")));
        for (String candidate : candidates) {
            if (profile.equalsIgnoreCase(candidate == null ? "" : candidate.trim())) {
                return true;
            }
        }
        return false;
    }

    private static List<String> splitCsv(String value) {
        List<String> result = new ArrayList<String>();
        if (value == null) {
            return result;
        }
        for (String item : value.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private void guardPostgresWhitelist(ConfigurableEnvironment environment) {
        String url = environment.getProperty(KEY_URL, "");
        if (!isPostgresUrl(url)) {
            return;
        }
        String database = resolveDatabase(url);
        String allowed = environment.getProperty(KEY_ALLOWED, "");
        if (!DatabaseConstraintInitializer.isDatabaseAllowed(database, allowed)) {
            throw new IllegalStateException("[6.2 预检] 拒绝连接非白名单 PostgreSQL 数据库：database="
                    + (database == null ? "<空>" : database)
                    + "，白名单=" + allowed
                    + "。该检查发生在建立 JDBC 连接之前，且不受 app.db.constraints.mode 影响；"
                    + "本阶段禁止连接现有 hospital 开发库。");
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    static boolean isPostgresUrl(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).startsWith(PG_PREFIX);
    }

    /**
     * 从 JDBC URL 解析数据库名，全程不建立连接。
     * 支持 {@code jdbc:postgresql://host:port/db?k=v} 与 {@code jdbc:postgresql:db}。
     */
    static String resolveDatabase(String url) {
        if (!isPostgresUrl(url)) {
            return null;
        }
        String rest = url.substring(PG_PREFIX.length());
        int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        int semicolon = rest.indexOf(';');
        if (semicolon >= 0) {
            rest = rest.substring(0, semicolon);
        }
        if (rest.startsWith("//")) {
            int slash = rest.indexOf('/', 2);
            if (slash < 0) {
                return null;
            }
            String database = rest.substring(slash + 1).trim();
            return database.isEmpty() ? null : database;
        }
        String database = rest.trim();
        return database.isEmpty() ? null : database;
    }
}
