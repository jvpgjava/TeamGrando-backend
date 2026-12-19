package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.bootstrap.web.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiAndSecurityTestProfileIT {

    @Autowired private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
    }

    @Test
    void actuatorHealthReturnsMinimalStatusAndSecurityHeaders() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/actuator/health")
                                        .header(RequestIdFilter.HEADER_NAME, "health-check-0001"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("UP"))
                        .andExpect(jsonPath("$.components").doesNotExist())
                        .andExpect(jsonPath("$.details").doesNotExist())
                        .andExpect(
                                header().string(RequestIdFilter.HEADER_NAME, "health-check-0001"))
                        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                        .andExpect(header().string("X-Frame-Options", "DENY"))
                        .andExpect(header().string("Referrer-Policy", "no-referrer"))
                        .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("jdbc:", "password", "stackTrace", "Exception");
    }

    @Test
    void nonPublicActuatorEndpointsAndPostHealthAreDenied() throws Exception {
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/actuator/health"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @WithMockUser
    void authenticatedUserStillDeniedOnRestrictedActuatorEndpoints() throws Exception {
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownBusinessRouteIsDeniedByDefaultWithRfc9457() throws Exception {
        mockMvc.perform(
                        get("/api/v1/protected-resource")
                                .header(RequestIdFilter.HEADER_NAME, "deny-default-0001"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://teamgrando.io/problems/unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").value("deny-default-0001"))
                .andExpect(jsonPath("$.instance").value("/api/v1/protected-resource"));
    }

    @Test
    void openApiRuntimeDocsAndV1GroupWorkInTestProfile() throws Exception {
        MvcResult rootDocs =
                mockMvc.perform(get("/api-docs"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.openapi").exists())
                        .andExpect(jsonPath("$.info.title").value("Team Grando API"))
                        .andExpect(jsonPath("$.info.version").value("v1"))
                        .andReturn();
        assertThat(rootDocs.getResponse().getContentAsString())
                .doesNotContain("PRIVATE KEY", "DB_PASSWORD");

        MvcResult v1Docs =
                mockMvc.perform(get("/api-docs/v1"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.openapi").exists())
                        .andExpect(jsonPath("$.info.title").value("Team Grando API"))
                        .andExpect(jsonPath("$.info.version").value("v1"))
                        .andReturn();
        assertThat(v1Docs.getResponse().getContentAsString())
                .doesNotContain("/api/v1/example", "/api/v1/hello");

        mockMvc.perform(get("/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.urls[?(@.name == 'v1')].url").value("/api-docs/v1"));
    }

    @Test
    void swaggerUiRedirectsAndServesUiPageInTestProfile() throws Exception {
        MvcResult redirectResult =
                mockMvc.perform(get("/api-docs/ui"))
                        .andExpect(status().is3xxRedirection())
                        .andReturn();

        String location = redirectResult.getResponse().getHeader("Location");
        assertThat(location).isNotBlank().contains("swagger-ui");

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }
}
