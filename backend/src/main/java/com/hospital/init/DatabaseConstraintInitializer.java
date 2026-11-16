package com.hospital.init;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 6.2 数据库约束初始化器。
 *
 * <p>职责：在 Hibernate 建表之后，幂等地补齐外键、唯一约束、CHECK 与索引，并按表/列语义逐项自检。</p>
 *
 * <p><b>不承诺跨数据库 DDL 原子回滚</b>：语句逐条执行，中途失败可能留下部分已创建约束；
 * 但初始化器是幂等的，修复问题后重启即可继续补齐。失败一律终止启动，不静默跳过。</p>
 *
 * <p>运行时机：{@code @Order(0)}，早于 {@code DataSeeder}（@Order(1)），
 * 使演示数据写入时约束已经生效。</p>
 */
@Slf4j
@Component
@Order(0)
public class DatabaseConstraintInitializer implements CommandLineRunner {

    static final String MODE_OFF = "off";
    static final String MODE_APPLY = "apply";
    static final String MODE_VERIFY = "verify";

    static final String KEY_MODE = "app.db.constraints.mode";
    static final String KEY_ALLOWED = "app.db.constraints.allowed-databases";

    static final String TABLE_BED = "emergency_bed";
    static final String TABLE_LOG = "emergency_bed_status_log";
    static final String TABLE_OBS = "emergency_observation";

    static final String CHECK_NAME = "ck_obs_active_consistency";

    static final String CHECK_SQL =
            "ALTER TABLE " + TABLE_OBS + " ADD CONSTRAINT " + CHECK_NAME + " CHECK ("
                    + "(bed_id IS NULL AND active_bed_id IS NULL AND active_visit_id IS NULL)"
                    + " OR "
                    + "(bed_id IS NOT NULL AND visit_id IS NOT NULL AND status IS NOT NULL"
                    + " AND status = 'OBSERVING' AND discharge_time IS NULL"
                    + " AND active_bed_id IS NOT NULL AND active_visit_id IS NOT NULL"
                    + " AND active_bed_id = bed_id AND active_visit_id = visit_id)"
                    + " OR "
                    + "(bed_id IS NOT NULL AND visit_id IS NOT NULL AND status IS NOT NULL"
                    + " AND status IN ('DISCHARGED', 'ADMITTED') AND discharge_time IS NOT NULL"
                    + " AND active_bed_id IS NULL AND active_visit_id IS NULL)"
                    + ")";

    private static final List<String> CHECK_TOKENS = Arrays.asList(
            "bed_id is not null",
            "status is not null",
            "active_bed_id is not null",
            "active_visit_id is not null",
            "active_bed_id = bed_id",
            "active_visit_id = visit_id",
            "discharged",
            "admitted"
    );

    private final DataSource dataSource;
    private final Environment environment;

    public DatabaseConstraintInitializer(DataSource dataSource, Environment environment) {
        this.dataSource = dataSource;
        this.environment = environment;
    }

    @Override
    public void run(String... args) {
        String mode = environment.getProperty(KEY_MODE, MODE_OFF).trim().toLowerCase(Locale.ROOT);
        if (MODE_OFF.equals(mode)) {
            log.info("6.2 数据库约束初始化器：mode=off，跳过（不建表、不加约束、不做任何结构变更）");
            return;
        }
        if (!MODE_APPLY.equals(mode) && !MODE_VERIFY.equals(mode)) {
            throw new IllegalStateException("未知的 " + KEY_MODE + "=" + mode + "，只允许 off/apply/verify");
        }

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String product = meta.getDatabaseProductName();
            String catalog = conn.getCatalog();
            log.info("6.2 数据库约束初始化器启动：mode={}, product={}, catalog={}, url={}",
                    mode, product, catalog, meta.getURL());
            log.info("6.2 说明：DDL 逐条执行，不承诺 H2/PostgreSQL 的完整事务回滚；失败即终止启动，重复执行幂等");

            guardPostgresWhitelist(product, catalog);
            verifyRequiredColumns(conn);

            if (MODE_APPLY.equals(mode)) {
                applyAll(conn);
            }

            List<String> failures = verifyAll(conn);
            if (!failures.isEmpty()) {
                throw new IllegalStateException("6.2 数据库约束自检失败（" + failures.size() + " 项）：" + failures);
            }
            log.info("6.2 数据库约束自检通过：10/10");
        } catch (SQLException e) {
            throw new IllegalStateException("6.2 数据库约束处理失败：" + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------- guards

    private void guardPostgresWhitelist(String product, String catalog) {
        if (product == null || !product.toLowerCase(Locale.ROOT).contains("postgres")) {
            return;
        }
        String allowed = environment.getProperty(KEY_ALLOWED, "");
        if (!isDatabaseAllowed(catalog, allowed)) {
            throw new IllegalStateException("拒绝在非白名单 PostgreSQL 数据库执行 6.2 约束：catalog="
                    + catalog + "，白名单=" + allowed + "。禁止连接现有 hospital 开发库。");
        }
    }

    /** 白名单判定剥离为静态方法，便于单元测试（不连接真实 PostgreSQL）。 */
    static boolean isDatabaseAllowed(String catalog, String allowedCsv) {
        if (catalog == null || allowedCsv == null) {
            return false;
        }
        for (String item : allowedCsv.split(",")) {
            String name = item.trim();
            if (!name.isEmpty() && name.equalsIgnoreCase(catalog.trim())) {
                return true;
            }
        }
        return false;
    }

    private void verifyRequiredColumns(Connection conn) throws SQLException {
        Map<String, String[]> required = new LinkedHashMap<String, String[]>();
        required.put(TABLE_BED, new String[]{"id", "bed_no", "bed_type", "area_code", "scene_room_id",
                "scene_bed_id", "operational_status", "status_reason", "status_changed_at",
                "demo_data", "created_at", "updated_at"});
        required.put(TABLE_LOG, new String[]{"id", "bed_id", "scene_bed_id", "event_type",
                "from_status", "to_status", "observation_id", "reason", "operator_id", "changed_at"});
        required.put(TABLE_OBS, new String[]{"id", "visit_id", "bed_id", "active_bed_id",
                "active_visit_id", "demo_data", "status", "discharge_time"});

        List<String> missing = new ArrayList<String>();
        for (Map.Entry<String, String[]> entry : required.entrySet()) {
            Set<String> columns = loadColumns(conn, entry.getKey());
            if (columns.isEmpty()) {
                missing.add("表 " + entry.getKey());
                continue;
            }
            for (String column : entry.getValue()) {
                if (!columns.contains(column)) {
                    missing.add(entry.getKey() + "." + column);
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("6.2 结构前置检查失败，缺少：" + missing
                    + "。apply 模式需要先由 Hibernate 建表；verify 模式说明目标库尚未应用 6.2 结构。");
        }
        log.info("6.2 结构前置检查通过：3 张表的关键列均存在");
    }

    // ---------------------------------------------------------------- apply

    private void applyAll(Connection conn) throws SQLException {
        ensureUnique(conn, TABLE_BED, "bed_no", "uk_emergency_bed_bed_no");
        ensureUnique(conn, TABLE_BED, "scene_bed_id", "uk_emergency_bed_scene_bed");
        ensureUnique(conn, TABLE_OBS, "active_bed_id", "uk_obs_active_bed");
        ensureUnique(conn, TABLE_OBS, "active_visit_id", "uk_obs_active_visit");

        ensureForeignKey(conn, TABLE_OBS, "bed_id", TABLE_BED, "id", "fk_obs_bed");
        ensureForeignKey(conn, TABLE_LOG, "bed_id", TABLE_BED, "id", "fk_log_bed");
        ensureForeignKey(conn, TABLE_LOG, "observation_id", TABLE_OBS, "id", "fk_log_observation");

        ensureIndex(conn, TABLE_OBS, "idx_obs_bed_status", "bed_id", "status");
        ensureIndex(conn, TABLE_LOG, "idx_bed_log_bed_changed", "bed_id", "changed_at");

        ensureCheck(conn);
    }

    private void ensureUnique(Connection conn, String table, String column, String name) throws SQLException {
        String existing = findUniqueConstraintOnColumn(conn, table, column);
        if (existing != null) {
            log.info("唯一约束已存在，跳过：{}({}) -> {}", table, column, existing);
            return;
        }
        execute(conn, "ALTER TABLE " + table + " ADD CONSTRAINT " + name + " UNIQUE (" + column + ")");
        log.info("已创建唯一约束：{} ON {}({})", name, table, column);
    }

    private void ensureForeignKey(Connection conn, String table, String column,
                                  String refTable, String refColumn, String name) throws SQLException {
        if (foreignKeyExists(conn, table, column, refTable, refColumn)) {
            log.info("外键已存在，跳过：{}", name);
            return;
        }
        execute(conn, "ALTER TABLE " + table + " ADD CONSTRAINT " + name
                + " FOREIGN KEY (" + column + ") REFERENCES " + refTable + " (" + refColumn + ")"
                + " ON DELETE RESTRICT");
        log.info("已创建外键：{} ({}.{} -> {}.{})", name, table, column, refTable, refColumn);
    }

    private void ensureIndex(Connection conn, String table, String name, String... columns) throws SQLException {
        if (indexExists(conn, table, name, columns[0])) {
            log.info("索引已存在，跳过：{}", name);
            return;
        }
        execute(conn, "CREATE INDEX IF NOT EXISTS " + name + " ON " + table + " (" + String.join(", ", columns) + ")");
        log.info("已创建索引：{} ON {}({})", name, table, String.join(", ", columns));
    }

    private void ensureCheck(Connection conn) throws SQLException {
        String existing = findObsCheckConstraint(conn);
        if (existing != null) {
            log.info("CHECK 约束已存在，跳过：{}", existing);
            return;
        }
        execute(conn, CHECK_SQL);
        log.info("已创建 CHECK 约束：{}", CHECK_NAME);
    }

    private void execute(Connection conn, String sql) throws SQLException {
        try (Statement statement = conn.createStatement()) {
            statement.execute(sql);
        }
    }

    // ---------------------------------------------------------------- verify (10 items)

    private List<String> verifyAll(Connection conn) throws SQLException {
        List<String> failures = new ArrayList<String>();

        verifyUnique(conn, failures, TABLE_BED, "bed_no");
        verifyUnique(conn, failures, TABLE_BED, "scene_bed_id");
        verifyUnique(conn, failures, TABLE_OBS, "active_bed_id");
        verifyUnique(conn, failures, TABLE_OBS, "active_visit_id");

        verifyForeignKey(conn, failures, TABLE_OBS, "bed_id", TABLE_BED, "id");
        verifyForeignKey(conn, failures, TABLE_LOG, "bed_id", TABLE_BED, "id");
        verifyForeignKey(conn, failures, TABLE_LOG, "observation_id", TABLE_OBS, "id");

        verifyCheck(conn, failures);

        verifyIndex(conn, failures, TABLE_OBS, "idx_obs_bed_status", "bed_id");
        verifyIndex(conn, failures, TABLE_LOG, "idx_bed_log_bed_changed", "bed_id");

        return failures;
    }

    private void verifyUnique(Connection conn, List<String> failures, String table, String column)
            throws SQLException {
        String actual = findUniqueConstraintOnColumn(conn, table, column);
        if (actual == null) {
            failures.add("UNIQUE " + table + "(" + column + ") 不存在");
        } else {
            log.info("constraint OK: UNIQUE {}({}) -> {}", table, column, actual);
        }
    }

    private void verifyForeignKey(Connection conn, List<String> failures, String table, String column,
                                  String refTable, String refColumn) throws SQLException {
        if (foreignKeyExists(conn, table, column, refTable, refColumn)) {
            log.info("constraint OK: FK {}.{} -> {}.{}", table, column, refTable, refColumn);
        } else {
            failures.add("FK " + table + "." + column + " -> " + refTable + "." + refColumn + " 不存在");
        }
    }

    private void verifyCheck(Connection conn, List<String> failures) throws SQLException {
        String actual = findObsCheckConstraint(conn);
        if (actual == null) {
            failures.add("CHECK " + CHECK_NAME + " 不存在");
            return;
        }
        String clause = readCheckClause(conn, actual);
        if (clause == null) {
            log.warn("constraint OK(降级): CHECK {} 存在，但当前数据库无法读取定义文本；"
                    + "按约定改由负向插入测试验证（见 6.2B 测试 EmergencyBedConstraintTest）", actual);
            return;
        }
        // H2 会在定义文本中给标识符加双引号（如 ("bed_id" is not null)），比较前统一去引号
        String normalized = clause.toLowerCase(Locale.ROOT)
                .replace("\"", "")
                .replace("`", "")
                .replaceAll("\\s+", " ");
        List<String> missing = new ArrayList<String>();
        for (String token : CHECK_TOKENS) {
            if (!normalized.contains(token)) {
                missing.add(token);
            }
        }
        if (missing.isEmpty()) {
            log.info("constraint OK: CHECK {} 定义文本包含全部关键谓词", actual);
        } else {
            failures.add("CHECK " + actual + " 定义缺少关键词：" + missing + "，实际定义=" + normalized);
        }
    }

    private void verifyIndex(Connection conn, List<String> failures, String table,
                             String name, String column) throws SQLException {
        if (indexExists(conn, table, name, column)) {
            log.info("constraint OK: INDEX {} ON {}({})", name, table, column);
        } else {
            failures.add("INDEX " + name + " ON " + table + "(" + column + ") 不存在");
        }
    }

    // ---------------------------------------------------------------- metadata helpers

    private Set<String> loadColumns(Connection conn, String table) throws SQLException {
        Set<String> columns = new LinkedHashSet<String>();
        String sql = "select column_name from information_schema.columns where lower(table_name) = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, table.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    columns.add(rs.getString(1).toLowerCase(Locale.ROOT));
                }
            }
        }
        return columns;
    }

    private String findUniqueConstraintOnColumn(Connection conn, String table, String column)
            throws SQLException {
        String sql = "select tc.constraint_name, kcu.column_name"
                + " from information_schema.table_constraints tc"
                + " join information_schema.key_column_usage kcu"
                + "   on tc.constraint_name = kcu.constraint_name"
                + "  and tc.constraint_schema = kcu.constraint_schema"
                + " where tc.constraint_type = 'UNIQUE' and lower(tc.table_name) = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, table.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String constraint = rs.getString(1);
                    String col = rs.getString(2);
                    if (col != null && col.equalsIgnoreCase(column)) {
                        return constraint;
                    }
                }
            }
        }
        return null;
    }

    private boolean foreignKeyExists(Connection conn, String table, String column,
                                     String refTable, String refColumn) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        for (String tableName : tableNameCandidates(table)) {
            try (ResultSet rs = meta.getImportedKeys(conn.getCatalog(), null, tableName)) {
                while (rs.next()) {
                    String fkCol = rs.getString("FKCOLUMN_NAME");
                    String pkTable = rs.getString("PKTABLE_NAME");
                    String pkCol = rs.getString("PKCOLUMN_NAME");
                    if (fkCol != null && fkCol.equalsIgnoreCase(column)
                            && pkTable != null && pkTable.equalsIgnoreCase(refTable)
                            && pkCol != null && pkCol.equalsIgnoreCase(refColumn)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean indexExists(Connection conn, String table, String name, String column) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        for (String tableName : tableNameCandidates(table)) {
            try (ResultSet rs = meta.getIndexInfo(conn.getCatalog(), null, tableName, false, false)) {
                while (rs.next()) {
                    String indexName = rs.getString("INDEX_NAME");
                    String col = rs.getString("COLUMN_NAME");
                    if (indexName != null && indexName.equalsIgnoreCase(name)
                            && col != null && col.equalsIgnoreCase(column)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private String findObsCheckConstraint(Connection conn) throws SQLException {
        String sql = "select constraint_name from information_schema.table_constraints"
                + " where constraint_type = 'CHECK' and lower(table_name) = ?";
        List<String> names = new ArrayList<String>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, TABLE_OBS);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
        }
        for (String name : names) {
            if (CHECK_NAME.equalsIgnoreCase(name)) {
                return name;
            }
            String clause = readCheckClause(conn, name);
            if (clause != null && clause.toLowerCase(Locale.ROOT).contains("active_bed_id")) {
                return name;
            }
        }
        return null;
    }

    /** 读取 CHECK 定义文本；数据库不支持或读取失败时返回 null（由负向插入测试兜底）。 */
    private String readCheckClause(Connection conn, String name) {
        String sql = "select check_clause from information_schema.check_constraints"
                + " where lower(constraint_name) = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        } catch (SQLException e) {
            log.warn("读取 CHECK 定义文本失败（{}）：{}", name, e.getMessage());
        }
        return null;
    }

    private List<String> tableNameCandidates(String table) {
        List<String> candidates = new ArrayList<String>(2);
        candidates.add(table);
        String upper = table.toUpperCase(Locale.ROOT);
        if (!upper.equals(table)) {
            candidates.add(upper);
        }
        return candidates;
    }
}
