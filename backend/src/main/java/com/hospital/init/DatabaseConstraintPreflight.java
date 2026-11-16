package com.hospital.init;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.Locale;

/**
 * 6.2 PostgreSQL 连接前白名单守卫。
 *
 * <p>执行时机由 Spring Boot 的 {@code EnvironmentPostProcessor} 保证：
 * 配置文件已加载、Profile 已解析，但 <b>DataSource、Hibernate、Repository、DataSeeder 都尚未创建</b>，
 * 因此拒绝发生在任何 JDBC 连接建立之前。</p>
 *
 * <p><b>与 {@code app.db.constraints.mode} 相互独立</b>：mode 只控制约束初始化器是否执行
 * DDL / verify，不控制是否允许连接某个 PostgreSQL 数据库。因此即使 mode=off，
 * 目标库不在白名单时仍会在连接前拒绝。</p>
 */
public class DatabaseConstraintPreflight implements EnvironmentPostProcessor, Ordered {

    private static final String KEY_ALLOWED = DatabaseConstraintInitializer.KEY_ALLOWED;
    private static final String KEY_URL = "spring.datasource.url";
    private static final String PG_PREFIX = "jdbc:postgresql:";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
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
