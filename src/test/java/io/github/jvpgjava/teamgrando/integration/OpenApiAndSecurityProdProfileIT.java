package io.github.jvpgjava.teamgrando.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class OpenApiAndSecurityProdProfileIT {

    @TempDir static Path keyTempDir;

    @Autowired private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureProdTestProperties(DynamicPropertyRegistry registry) throws Exception {
        PostgresTestSupport.registerTestDatabaseProperties(registry);

        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair keyPair = keyGen.generateKeyPair();

        Path privatePem = keyTempDir.resolve("test-jwt-private.pem");
        Path publicPem = keyTempDir.resolve("test-jwt-public.pem");
        Files.writeString(
                privatePem,
                "-----BEGIN "
                        + "PRIVATE KEY-----\n"
                        + Base64.getMimeEncoder(64, new byte[] {'\n'})
                                .encodeToString(keyPair.getPrivate().getEncoded())
                        + "\n-----END "
                        + "PRIVATE KEY-----\n");
        Files.writeString(
                publicPem,
                "-----BEGIN PUBLIC KEY-----\n"
                        + Base64.getMimeEncoder(64, new byte[] {'\n'})
                                .encodeToString(keyPair.getPublic().getEncoded())
                        + "\n-----END PUBLIC KEY-----\n");

        byte[] aesKey = new byte[32];
        new SecureRandom().nextBytes(aesKey);

        registry.add("app.security.jwt.private-key-path", () -> privatePem.toString());
        registry.add("app.security.jwt.public-key-path", () -> publicPem.toString());
        registry.add(
                "app.security.mfa.encryption-key-base64",
                () -> Base64.getEncoder().encodeToString(aesKey));
    }

    @Test
    void healthRemainsRestrictedInProdProfile() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api-docs",
                "/api-docs/v1",
                "/api-docs/ui",
                "/api-docs/swagger-config",
                "/swagger-ui/index.html",
                "/swagger-ui/swagger-ui.css",
                "/swagger-ui.html",
                "/actuator/env"
            })
    void swaggerAndInternalEndpointsAreDeniedForAnonymousInProd(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(
            strings = {
                "/api-docs",
                "/api-docs/v1",
                "/api-docs/ui",
                "/api-docs/swagger-config",
                "/swagger-ui/index.html",
                "/swagger-ui/swagger-ui.css",
                "/swagger-ui.html",
                "/actuator/env"
            })
    void swaggerAndInternalEndpointsAreDeniedEvenForAuthenticatedInProd(String path)
            throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
