package com.hospital;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 智慧医院信息系统 - 后端服务启动类。
 *
 * <p>默认 profile 使用内嵌 H2，可立即运行（mvn spring-boot:run）。
 * 切换真实 PostgreSQL/Redis：-Dspring-profiles.active=dev（或环境变量 SPRING_PROFILES_ACTIVE=dev）。</p>
 */
@SpringBootApplication
@EnableScheduling
public class HospitalApplication {

    public static void main(String[] args) {
        SpringApplication.run(HospitalApplication.class, args);
    }
}
