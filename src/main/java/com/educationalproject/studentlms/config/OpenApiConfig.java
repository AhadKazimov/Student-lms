package com.educationalproject.studentlms.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API description for Swagger UI (/swagger-ui.html). Adds an "Authorize" button: log in with
 * POST /api/auth/login, paste the token, and every request from the page sends it.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearer-jwt";

    @Bean
    public OpenAPI studentLmsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Student LMS API")
                        .version("1.0")
                        .description("Log in with POST /api/auth/login, copy the token from the response, "
                                + "click Authorize and paste it. Errors look like {\"error\": \"message\"}."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
