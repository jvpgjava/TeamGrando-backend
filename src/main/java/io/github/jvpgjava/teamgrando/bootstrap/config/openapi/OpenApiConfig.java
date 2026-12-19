package io.github.jvpgjava.teamgrando.bootstrap.config.openapi;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(OpenApiProperties.class)
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = ApiSecurityConstants.BEARER_AUTH_SCHEME;

    @Bean
    public OpenAPI teamGrandoOpenApi() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("Team Grando API")
                                .version("v1")
                                .description("API REST versionada (v1) da plataforma Team Grando."))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BEARER_AUTH_SCHEME,
                                        new SecurityScheme()
                                                .name(BEARER_AUTH_SCHEME)
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("JWT")
                                                .description(
                                                        "JWT RS256 de curta duração enviado no"
                                                                + " cabeçalho Authorization.")));
    }

    @Bean
    public GroupedOpenApi apiV1Group() {
        return GroupedOpenApi.builder().group("v1").pathsToMatch("/api/v1/**").build();
    }
}
