package com.hospital.phase62;

import com.hospital.init.DatabaseConstraintInitializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 6.2B：CHECK / FK 负向用例。
 *
 * <p>全部使用 JdbcTemplate 直接写 SQL，绕过 JPA 校验与 Bean Validation，
 * 并断言根因是 SQLException，证明数据确实到达数据库约束层。</p>
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmergencyBedConstraintTest {

    private static final String OBS_INSERT = "insert into emergency_observation "
            + "(obs_no, visit_id, patient_id, bed_id, active_bed_id, active_visit_id, status,"
            + " admit_time, discharge_time, demo_data, bed_no) "
            + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String BED_INSERT = "insert into emergency_bed "
            + "(bed_no, bed_type, area_code, scene_room_id, scene_bed_id, operational_status,"
            + " demo_data, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private static final String LOG_INSERT = "insert into emergency_bed_status_log "
            + "(bed_id, scene_bed_id, event_type, from_status, to_status, observation_id,"
            + " reason, operator_id, changed_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?)";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long bedId;

    @BeforeEach
    void setUp() {
        runInitializer();
        jdbcTemplate.update("delete from emergency_bed_status_log");
        jdbcTemplate.update("delete from emergency_observation");
        jdbcTemplate.update("delete from emergency_bed");
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("insert into emergency_bed "
                        + "(bed_no, bed_type, area_code, scene_room_id, scene_bed_id, operational_status,"
                        + " demo_data, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "OBS-29-01", "OBSERVATION", "ED-OBS", "f1-r29", "b29-01", "AVAILABLE", true, now, now);
        bedId = jdbcTemplate.queryForObject(
                "select id from emergency_bed where bed_no = ?", Long.class, "OBS-29-01");
    }

    // ------------------------------------------------ 拒绝用例（9）

    @Test
    @DisplayName("N1 在观但两个 active 均为空 -> CHECK 拒绝")
    void rejectObservingWithoutActiveIds() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N1", null, null));
    }

    @Test
    @DisplayName("N2 在观且 active_bed 为空、active_visit 有值 -> CHECK 拒绝")
    void rejectObservingWithoutActiveBed() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N2", null, 1L));
    }

    @Test
    @DisplayName("N3 在观且 active_bed 有值、active_visit 为空 -> CHECK 拒绝")
    void rejectObservingWithoutActiveVisit() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N3", bedId, null));
    }

    @Test
    @DisplayName("N4 active_bed_id 与 bed_id 不一致 -> CHECK 拒绝")
    void rejectActiveBedMismatch() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N4", bedId + 1000, 1L));
    }

    @Test
    @DisplayName("N5 active_visit_id 与 visit_id 不一致 -> CHECK 拒绝")
    void rejectActiveVisitMismatch() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N5", bedId, 999999L));
    }

    @Test
    @DisplayName("N6 已结束记录仍保留 active 值 -> CHECK 拒绝")
    void rejectEndedWithActiveIds() {
        Object[] args = { "N6", 1L, 1L, bedId, bedId, 1L, "DISCHARGED",
                Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()), false, "OBS-29-01" };
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", args);
    }

    @Test
    @DisplayName("N7 status 为 NULL（其余构造接近 B 分支） -> 数据库 NOT NULL 拒绝")
    void rejectNullStatus() {
        Object[] args = { "N7", 1L, 1L, bedId, null, null, null,
                Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()), false, "OBS-29-01" };
        assertRejected("NULL NOT ALLOWED", args);
    }

    @Test
    @DisplayName("N8 UNKNOWN 哨兵：bed_id 为 NULL 但两个 active 非空 -> CHECK 拒绝（不得放行）")
    void rejectUnknownEscape() {
        assertRejected("CK_OBS_ACTIVE_CONSISTENCY", observing("N8", bedId, 1L, null));
    }

    @Test
    @DisplayName("N9 bed_id 指向不存在的床位（其余满足 CHECK） -> 外键拒绝")
    void rejectMissingBedForeignKey() {
        assertRejected("FK_OBS_BED", observing("N9", 888888L, 1L, 888888L));
    }

    // ------------------------------------------------ 合法用例（3）

    @Test
    @DisplayName("P1 合法在观记录（A 形态） -> 允许")
    void acceptValidObserving() {
        assertEquals(1, jdbcTemplate.update(OBS_INSERT, observing("P1", bedId, 1L)));
    }

    @Test
    @DisplayName("P2 合法已结束记录（B 形态） -> 允许")
    void acceptValidDischarged() {
        Object[] args = { "P2", 2L, 1L, bedId, null, null, "DISCHARGED",
                Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()), false, "OBS-29-01" };
        assertEquals(1, jdbcTemplate.update(OBS_INSERT, args));
    }

    @Test
    @DisplayName("P3 6.1 历史记录（C 形态：bed_id 与 active 全空） -> 允许")
    void acceptHistoricalRecord() {
        Object[] args = { "P3", 3L, 1L, null, null, null, "OBSERVING",
                Timestamp.valueOf(LocalDateTime.now()), null, false, null };
        assertEquals(1, jdbcTemplate.update(OBS_INSERT, args));
    }

    // ------------------------------------------------ 唯一约束 / 外键行为（6）

    @Test
    @DisplayName("U1 重复 bed_no -> UNIQUE 拒绝")
    void rejectDuplicateBedNo() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        assertRejectedSql("BED_NO", BED_INSERT,
                "OBS-29-01", "OBSERVATION", "ED-OBS", "f1-r30", "b30-01", "AVAILABLE", true, now, now);
        assertEquals(1, count("emergency_bed"), "重复 bed_no 不得写入第二行");
    }

    @Test
    @DisplayName("U2 重复 scene_bed_id -> UNIQUE 拒绝")
    void rejectDuplicateSceneBedId() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        assertRejectedSql("SCENE_BED_ID", BED_INSERT,
                "OBS-29-02", "OBSERVATION", "ED-OBS", "f1-r29", "b29-01", "AVAILABLE", true, now, now);
        assertEquals(1, count("emergency_bed"), "重复 scene_bed_id 不得写入第二行");
    }

    @Test
    @DisplayName("U3 两条在观记录使用同一 active_bed_id -> UNIQUE 拒绝")
    void rejectDuplicateActiveBedId() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        assertEquals(1, jdbcTemplate.update(OBS_INSERT, observing("U3-A", bedId, 1L)));
        Object[] conflicting = { "U3-B", 2L, 1L, bedId, bedId, 2L, "OBSERVING",
                now, null, false, "OBS-29-01" };
        assertRejectedSql("ACTIVE_BED_ID", OBS_INSERT, conflicting);
        assertEquals(1, count("emergency_observation"), "重复 active_bed_id 不得写入第二行");
    }

    @Test
    @DisplayName("U4 两条在观记录使用同一 active_visit_id -> UNIQUE 拒绝")
    void rejectDuplicateActiveVisitId() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update(BED_INSERT, "OBS-30-01", "OBSERVATION", "ED-OBS", "f1-r30", "b30-01",
                "AVAILABLE", true, now, now);
        Long secondBedId = jdbcTemplate.queryForObject(
                "select id from emergency_bed where bed_no = ?", Long.class, "OBS-30-01");

        assertEquals(1, jdbcTemplate.update(OBS_INSERT, observing("U4-A", bedId, 1L)));
        Object[] conflicting = { "U4-B", 1L, 1L, secondBedId, secondBedId, 1L, "OBSERVING",
                now, null, false, "OBS-30-01" };
        assertRejectedSql("ACTIVE_VISIT_ID", OBS_INSERT, conflicting);
        assertEquals(1, count("emergency_observation"), "重复 active_visit_id 不得写入第二行");
    }

    @Test
    @DisplayName("F1 状态日志引用不存在的床位 -> FK 拒绝")
    void rejectLogWithMissingBed() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        assertRejectedSql("FK_LOG_BED", LOG_INSERT,
                777777L, "b29-01", "ASSIGNED", null, "OCCUPIED", null, null, null, now);
        assertEquals(0, count("emergency_bed_status_log"));
    }

    @Test
    @DisplayName("F2 状态日志引用不存在的留观记录 -> FK 拒绝")
    void rejectLogWithMissingObservation() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        assertRejectedSql("FK_LOG_OBSERVATION", LOG_INSERT,
                bedId, "b29-01", "ASSIGNED", null, "OCCUPIED", 888888L, null, null, now);
        assertEquals(0, count("emergency_bed_status_log"));
    }

    // ------------------------------------------------ helpers

    private Object[] observing(String obsNo, Long activeBedId, Long activeVisitId) {
        return observing(obsNo, activeBedId, activeVisitId, bedId);
    }

    private Object[] observing(String obsNo, Long activeBedId, Long activeVisitId, Long bedIdValue) {
        return new Object[]{ obsNo, 1L, 1L, bedIdValue, activeBedId, activeVisitId, "OBSERVING",
                Timestamp.valueOf(LocalDateTime.now()), null, false, "OBS-29-01" };
    }

    private void assertRejected(String expectedToken, Object... args) {
        assertRejectedSql(expectedToken, OBS_INSERT, args);
        assertEquals(0, count("emergency_observation"), "被拒绝的行不得残留");
    }

    private void assertRejectedSql(String expectedToken, String sql, Object... args) {
        try {
            jdbcTemplate.update(sql, args);
            fail("数据库应拒绝该行，但插入成功；期望命中约束：" + expectedToken);
        } catch (DataIntegrityViolationException e) {
            Throwable root = e.getMostSpecificCause();
            assertTrue(root instanceof SQLException,
                    "必须由数据库约束层拒绝，实际根因类型=" + root.getClass().getName() + "，信息=" + root.getMessage());
            String message = String.valueOf(e.getMessage()).toUpperCase(Locale.ROOT);
            assertTrue(message.contains(expectedToken.toUpperCase(Locale.ROOT)),
                    "错误信息未命中 " + expectedToken + "，实际=" + e.getMessage());
        }
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }

    private void runInitializer() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("app.db.constraints.mode", "apply");
        env.setProperty("app.db.constraints.allowed-databases", "hospital_phase62_test");
        new DatabaseConstraintInitializer(dataSource, env).run();
    }
}
