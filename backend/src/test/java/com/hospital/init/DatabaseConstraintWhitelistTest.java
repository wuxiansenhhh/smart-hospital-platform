package com.hospital.init;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2B：PostgreSQL 库名白名单判定（纯逻辑，不连接数据库）。
 */
class DatabaseConstraintWhitelistTest {

    @Test
    @DisplayName("白名单内的测试库允许执行")
    void allowsWhitelistedDatabase() {
        assertTrue(DatabaseConstraintInitializer.isDatabaseAllowed(
                "hospital_phase62_test", "hospital_phase62_test,hospital_phase62_ci"));
        assertTrue(DatabaseConstraintInitializer.isDatabaseAllowed(
                "HOSPITAL_PHASE62_CI", "hospital_phase62_test, hospital_phase62_ci"));
    }

    @Test
    @DisplayName("现有 hospital 开发库及空值一律拒绝")
    void rejectsExistingOrEmptyDatabase() {
        assertFalse(DatabaseConstraintInitializer.isDatabaseAllowed(
                "hospital", "hospital_phase62_test,hospital_phase62_ci"));
        assertFalse(DatabaseConstraintInitializer.isDatabaseAllowed(null, "hospital_phase62_test"));
        assertFalse(DatabaseConstraintInitializer.isDatabaseAllowed("hospital_phase62_test", ""));
    }
}
