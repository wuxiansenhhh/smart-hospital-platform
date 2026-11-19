package com.hospital.phase62;

import com.hospital.HospitalApplication;
import com.hospital.init.EmergencyBedDemoSeeder;
import com.hospital.repository.EmergencyBedRepository;
import com.hospital.repository.PatientRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 6.2C：演示 Seeder 的 Profile 加载矩阵与启动前拒绝。
 *
 * <ul>
 *   <li>无 demo profile：不加载 Seeder，不创建演示床位。</li>
 *   <li>demo + 开关 false：不加载 Seeder。</li>
 *   <li>demo + 开关 true：允许（由 EmergencyBedDemoSeederTest 覆盖真实初始化）。</li>
 *   <li>demo + dev / demo + prod + 开关 true：Spring Context refresh 之前拒绝启动。</li>
 * </ul>
 */
class EmergencyBedDemoSeederGuardTest {

    @Nested
    @SpringBootTest(properties = {
            "spring.datasource.url=jdbc:h2:mem:guard-default;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
    })
    @DisplayName("默认环境：不加载演示 Seeder")
    class WithoutDemoProfile {

        @Autowired
        private ApplicationContext context;
        @Autowired
        private EmergencyBedRepository bedRepository;
        @Autowired
        private PatientRepository patientRepository;

        @Test
        void seederIsNotLoadedAndNoDemoBedsExist() {
            assertEquals(0, context.getBeanNamesForType(EmergencyBedDemoSeeder.class).length,
                    "非 demo profile 不得注册演示 Seeder");
            assertEquals(0, bedRepository.count(), "非 demo 环境不得创建急诊床位");
            assertFalse(patientRepository.findByIdCard("DEMO00000000000001").isPresent(),
                    "非 demo 环境不得创建演示患者");
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "app.demo-data.enabled=false",
            "spring.datasource.url=jdbc:h2:mem:guard-demo-off;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
    })
    @ActiveProfiles("demo")
    @DisplayName("demo 但开关 false：不加载演示 Seeder")
    class DemoProfileDisabledSwitch {

        @Autowired
        private ApplicationContext context;
        @Autowired
        private EmergencyBedRepository bedRepository;
        @Autowired
        private PatientRepository patientRepository;

        @Test
        void seederIsNotLoadedWhenSwitchOff() {
            assertEquals(0, context.getBeanNamesForType(EmergencyBedDemoSeeder.class).length,
                    "开关 false 时不得注册演示 Seeder");
            assertEquals(0, bedRepository.count(), "开关 false 时不得创建急诊床位");
            assertFalse(patientRepository.findByIdCard("DEMO00000000000001").isPresent(),
                    "开关 false 时不得创建演示患者");
        }
    }

    @Test
    @DisplayName("demo+dev 且开关 true：Context refresh 之前拒绝启动")
    void demoWithDevIsRejectedBeforeRefresh() {
        Throwable error = startWithProfiles("demo", "dev");
        assertTrue(hasMessage(error, "demo+dev"), "实际异常=" + describe(error));
        assertTrue(hasMessage(error, "Context refresh"), "拒绝信息应声明发生在 refresh 之前");
    }

    @Test
    @DisplayName("demo+prod 且开关 true：Context refresh 之前拒绝启动")
    void demoWithProdIsRejectedBeforeRefresh() {
        Throwable error = startWithProfiles("demo", "prod");
        assertTrue(hasMessage(error, "demo+prod"), "实际异常=" + describe(error));
    }

    private Throwable startWithProfiles(String... profiles) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(HospitalApplication.class);
        String activeProfiles = String.join(",", profiles);
        return assertThrows(Throwable.class, () -> builder.run(
                "--spring.profiles.active=" + activeProfiles,
                "--app.demo-data.enabled=true",
                "--server.port=0"));
    }

    private static boolean hasMessage(Throwable error, String expected) {
        Throwable current = error;
        while (current != null) {
            if (current.getMessage() != null && current.getMessage().contains(expected)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String describe(Throwable error) {
        StringBuilder builder = new StringBuilder();
        Throwable current = error;
        while (current != null) {
            builder.append(current.getClass().getSimpleName()).append(": ")
                    .append(current.getMessage()).append(" | ");
            current = current.getCause();
        }
        return builder.toString();
    }
}
