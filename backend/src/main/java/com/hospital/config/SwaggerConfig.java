package com.hospital.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI 文档配置。
 * 访问地址：http://localhost:8080/swagger-ui.html
 */
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI hospitalOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("智慧医院信息系统 API")
                        .description("省级智慧医院信息系统接口文档。当前 Phase 1：预约挂号垂直切片 + AI Mock 桩。")
                        .version("1.0.0")
                        .contact(new Contact().name("Hospital Dev Team")));
    }
}
