package io.github.jvpgjava.teamgrando.bootstrap.config.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(OpenApiProperties.class)
public class OpenApiConfig {

    @Bean
    public OpenAPI teamGrandoOpenApi() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("Team Grando API")
                                .version("v1")
                                .description(
                                        "API REST versionada (v1) da plataforma Team Grando."));
    }

    @Bean
    public GroupedOpenApi apiV1Group() {
        return GroupedOpenApi.builder().group("v1").pathsToMatch("/api/v1/**").build();
    }
}
