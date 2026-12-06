package com.quizverse.chassis.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/** OpenAPI document of every service; server "/" so "Try it out" in the gateway's Swagger UI goes through the gateway. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    @ConditionalOnMissingBean
    public OpenAPI quizverseOpenApi(@Value("${spring.application.name}") String app) {
        return new OpenAPI()
                .info(new Info().title("QuizVerse " + app).version("1.0.0"))
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
