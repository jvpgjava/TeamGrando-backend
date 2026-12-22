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
    void openApiRuntimeDocsExposeF02EndpointsSchemasAndApiDocsInterfaceAnnotations()
            throws Exception {
        MvcResult v1Docs =
                mockMvc.perform(get("/api-docs/v1"))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                        .andExpect(jsonPath("$.openapi").exists())
                        .andExpect(jsonPath("$.info.title").value("Team Grando API"))
                        .andExpect(jsonPath("$.info.version").value("v1"))
                        .andExpect(
                                jsonPath("$.components.securitySchemes.bearerAuth.scheme")
                                        .value("bearer"))
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/login'].post.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/refresh'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/logout'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/invitations/accept'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/auth/password/reset-request'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/password/reset'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/mfa/enroll'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/auth/mfa/verify'].post.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/me'].get.summary").isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/me'].patch.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/permissions'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/sessions'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/sessions/{id}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/consents'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/consents'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/privacy-requests'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/privacy-requests/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/students'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/students'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/students/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/students/{id}/invite'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/accounts/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/coach-assignments'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/coach-assignments/{id}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/assets'].post.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/assets/{id}'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/assets/{id}/download'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/assets/{id}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/notifications'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/notifications/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/notification-preferences'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/audit'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/exercises'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/exercises'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/exercises/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/plans'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/plans'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/plans/{id}/draft'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/plans/{id}/draft'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/plans/{id}/publish'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/assignments'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/coach/assignments/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/training-plans'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/workout-sessions'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/workout-sessions'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/workout-sessions/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/sets'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/sets/{setId}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/sets/{setId}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/complete'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/cancel'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/workout-sessions/{id}/corrections'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/coach/students/{id}/workout-sessions'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/progression'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/coach/students/{id}/progression'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/wallet'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/ledger'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/game/levels'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/game/rules'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/game/rules'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/game/rules/{id}/activate'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/game/reversals'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/habit-templates'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/habit-templates'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/habits'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/habits'].post.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/habits/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/habits/{id}/checkins'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/habit-checkins'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/habit-reviews'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/habit-checkins/{id}/review'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/habit-checkins/{id}/appeals'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/appeals/{id}/resolve'].post.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/foods'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/meal-logs'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/meal-logs'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/meal-logs/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/meal-logs/{id}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/nutrition-summary'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/label-scans'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/label-scans/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/label-scans/{id}/confirm'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/diet-plans'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/nutritionist/diet-plans'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/nutritionist/diet-plans/{id}/publish'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/measurements'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/measurements'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/measurements/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/measurements/{id}'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/me/goals'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/goals'].post.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/goals/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/goals/{id}/reflections'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/coach/students/{id}/shared-health-summary'].get.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/seasons'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/seasons/{id}/ranking'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/seasons/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/seasons/{id}/participation'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/seasons/{id}/participation'].delete.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/seasons'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/seasons'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/seasons/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/seasons/{id}/close'].post.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.paths['/api/v1/rewards'].get.summary").isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/redemptions'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/redemptions'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/me/redemptions/{id}'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/me/redemptions/{id}/cancel'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/rewards'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/rewards'].post.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/rewards/{id}'].patch.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath("$.paths['/api/v1/admin/redemptions'].get.summary")
                                        .isNotEmpty())
                        .andExpect(
                                jsonPath(
                                                "$.paths['/api/v1/admin/redemptions/{id}/transition'].post.summary")
                                        .isNotEmpty())
                        .andExpect(jsonPath("$.components.schemas.LoginRequest").exists())
                        .andExpect(jsonPath("$.components.schemas.AuthTokensResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.MeProfileResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.AssetMetadataResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.NotificationPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.AuditPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.ExercisePageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.PlanVersionResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.TrainingAssignmentPageResponse")
                                        .exists())
                        .andExpect(jsonPath("$.components.schemas.WorkoutSessionResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.WorkoutSetResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.WorkoutCorrectionResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.WorkoutSessionPageResponse")
                                        .exists())
                        .andExpect(
                                jsonPath("$.components.schemas.ProgressionOverviewResponse")
                                        .exists())
                        .andExpect(jsonPath("$.components.schemas.WalletResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.LedgerPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.GameLevelsResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.GameRuleResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.ReversalResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.HabitTemplateResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.HabitGoalResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.HabitCheckinPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.ReviewResultResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.ResolveAppealResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.FoodPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.MealLogPageResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.NutritionSummaryResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.LabelScanResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.ConfirmLabelScanResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.DietPlansResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.DietPlanResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.MeasurementPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.MeasurementResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.HealthGoalResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.GoalReflectionResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.SharedHealthSummaryResponse")
                                        .exists())
                        .andExpect(jsonPath("$.components.schemas.SeasonResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.RankingPageResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.MySeasonStatusResponse").exists())
                        .andExpect(
                                jsonPath("$.components.schemas.SeasonParticipationResponse")
                                        .exists())
                        .andExpect(jsonPath("$.components.schemas.CloseSeasonResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.RewardCatalogResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.RewardProductResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.RedemptionResponse").exists())
                        .andExpect(jsonPath("$.components.schemas.RedemptionPageResponse").exists())
                        .andReturn();
        assertThat(v1Docs.getResponse().getContentAsString())
                .doesNotContain("PRIVATE KEY", "DB_PASSWORD", "/api/v1/example");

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
