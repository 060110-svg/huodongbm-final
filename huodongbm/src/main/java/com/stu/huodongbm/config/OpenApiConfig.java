package com.stu.huodongbm.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置：启动后访问 /swagger-ui.html。
 * 调试带鉴权接口时，先调 /api/login 拿到 token，再点右上角 Authorize 填入即可。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI huodongbmOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("校园活动报名系统 API")
                        .description("前后端分离 REST 接口：活动管理、在线报名、审核、签到、通知")
                        .version("v1.0"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
