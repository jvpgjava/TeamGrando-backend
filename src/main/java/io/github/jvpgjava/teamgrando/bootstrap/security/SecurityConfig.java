package io.github.jvpgjava.teamgrando.bootstrap.security;

import io.github.jvpgjava.teamgrando.bootstrap.config.openapi.OpenApiProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] ACTUATOR_HEALTH_PATHS = {
        "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"
    };

    private static final String[] OPENAPI_PATHS = {
        "/api-docs", "/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
    };

    private static final String[] PUBLIC_AUTH_POST_PATHS = {
        "/api/v1/auth/login",
        "/api/v1/auth/refresh",
        "/api/v1/auth/logout",
        "/api/v1/auth/invitations/accept",
        "/api/v1/auth/password/reset-request",
        "/api/v1/auth/password/reset"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            OpenApiProperties openApiProperties,
            ProblemSecurityHandlers problemSecurityHandlers,
            JwtAuthenticationFilter jwtAuthenticationFilter)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers ->
                        headers.contentTypeOptions(Customizer.withDefaults())
                                .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                                .referrerPolicy(referrer ->
                                        referrer.policy(
                                                ReferrerPolicyHeaderWriter.ReferrerPolicy
                                                        .NO_REFERRER)))
                .exceptionHandling(exceptions ->
                        exceptions
                                .authenticationEntryPoint(problemSecurityHandlers)
                                .accessDeniedHandler(problemSecurityHandlers))
                .addFilterBefore(
                        jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> {
                    authorize
                            .requestMatchers(HttpMethod.GET, ACTUATOR_HEALTH_PATHS)
                            .permitAll()
                            .requestMatchers("/actuator/**")
                            .denyAll()
                            .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_POST_PATHS)
                            .permitAll();
                    if (openApiProperties.enabled()) {
                        authorize.requestMatchers(HttpMethod.GET, OPENAPI_PATHS).permitAll();
                    } else {
                        authorize.requestMatchers(OPENAPI_PATHS).denyAll();
                    }
                    authorize.anyRequest().authenticated();
                })
                .build();
    }
}
