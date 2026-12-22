package io.github.jvpgjava.teamgrando.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.jvpgjava.teamgrando.identity.adapter.out.security.InMemoryAuthThrottleAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import io.github.jvpgjava.teamgrando.notification.application.port.in.OutboxProcessingUseCase;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NutritionEndToEndIT {

    @TempDir static Path mediaTempDir;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcClient jdbc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private PasswordHasherPort passwordHasher;
    @Autowired private MediaAssetRepository mediaAssetRepository;
    @Autowired private OutboxProcessingUseCase outboxProcessor;
    @Autowired private InMemoryAuthThrottleAdapter throttleAdapter;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        PostgresTestSupport.registerTestDatabaseProperties(registry);
        registry.add("app.media.root", () -> mediaTempDir.toString());
        registry.add("app.media.max-image-bytes", () -> "65536");
    }

    @BeforeEach
    void resetState() {
        jdbc.sql("DELETE FROM reward_stock_movement").update();
        jdbc.sql("DELETE FROM reward_redemption").update();
        jdbc.sql("DELETE FROM reward_product").update();
        jdbc.sql("DELETE FROM season_snapshot").update();
        jdbc.sql("DELETE FROM season_score_event").update();
        jdbc.sql("DELETE FROM season_score").update();
        jdbc.sql("DELETE FROM season_participation").update();
        jdbc.sql("DELETE FROM season_rank_tier").update();
        jdbc.sql("DELETE FROM season_period").update();
        jdbc.sql("DELETE FROM health_goal_reflection").update();
        jdbc.sql("DELETE FROM health_goal").update();
        jdbc.sql("DELETE FROM health_measurement").update();
        jdbc.sql("DELETE FROM nutrition_diet_item").update();
        jdbc.sql("DELETE FROM nutrition_diet_plan").update();
        jdbc.sql("DELETE FROM nutrition_meal_log").update();
        jdbc.sql("DELETE FROM nutrition_label_scan").update();
        jdbc.sql("DELETE FROM nutrition_food WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM habit_appeal").update();
        jdbc.sql("DELETE FROM habit_review").update();
        jdbc.sql("DELETE FROM habit_checkin").update();
        jdbc.sql("DELETE FROM habit_goal").update();
        jdbc.sql("DELETE FROM habit_template WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM game_ledger_entry").update();
        jdbc.sql("DELETE FROM game_balance").update();
        jdbc.sql("DELETE FROM game_account").update();
        jdbc.sql("DELETE FROM game_rule WHERE version_number > 1").update();
        jdbc.sql("UPDATE game_rule SET status = 'ACTIVE' WHERE version_number = 1").update();
        jdbc.sql("DELETE FROM progression_rebuild_job").update();
        jdbc.sql("DELETE FROM progression_exercise_daily").update();
        jdbc.sql("DELETE FROM training_workout_correction").update();
        jdbc.sql("DELETE FROM training_workout_set").update();
        jdbc.sql("DELETE FROM training_workout_session").update();
        jdbc.sql("DELETE FROM training_plan_assignment").update();
        jdbc.sql("DELETE FROM training_prescribed_exercise").update();
        jdbc.sql("DELETE FROM training_plan_day").update();
        jdbc.sql("DELETE FROM training_plan_version").update();
        jdbc.sql("DELETE FROM training_plan").update();
        jdbc.sql("DELETE FROM training_exercise").update();
        jdbc.sql("DELETE FROM infra_inbox").update();
        jdbc.sql("DELETE FROM infra_outbox").update();
        jdbc.sql("DELETE FROM audit_entry").update();
        jdbc.sql("DELETE FROM notification_item").update();
        jdbc.sql("DELETE FROM notification_preference").update();
        jdbc.sql("DELETE FROM media_asset_grant").update();
        jdbc.sql("DELETE FROM media_asset").update();
        jdbc.sql("DELETE FROM identity_privacy_request").update();
        jdbc.sql("DELETE FROM identity_consent").update();
        jdbc.sql("DELETE FROM identity_password_reset_token").update();
        jdbc.sql("DELETE FROM identity_invitation").update();
        jdbc.sql("DELETE FROM identity_coach_assignment").update();
        jdbc.sql("DELETE FROM identity_mfa_recovery_code").update();
        jdbc.sql("DELETE FROM identity_mfa_factor").update();
        jdbc.sql("DELETE FROM identity_session").update();
        jdbc.sql("DELETE FROM identity_audit_event").update();
        jdbc.sql("DELETE FROM identity_role_assignment").update();
        jdbc.sql("DELETE FROM identity_account").update();
        throttleAdapter.clearAll();
    }

    @Test
    void diaryProportionalMathUnknownsReflectionCapLabelScanFallbackAndAdr08GateOffEndToEnd()
            throws Exception {
        Account studentA =
                createAccount("student.nutri.a@teamgrando.local", "Aluno A", Set.of(Role.STUDENT));
        createAccount("student.nutri.b@teamgrando.local", "Aluno B", Set.of(Role.STUDENT));
        createAccount("nutri.gateoff@teamgrando.local", "Nutri GateOff", Set.of(Role.NUTRITIONIST));

        String tokenA = loginMobile("student.nutri.a@teamgrando.local");
        String tokenB = loginMobile("student.nutri.b@teamgrando.local");
        String nutriToken = loginMobile("nutri.gateoff@teamgrando.local");

        // 1. Search catalog foods (5 V9 seed foods)
        MvcResult foodsRes =
                mockMvc.perform(
                                get("/api/v1/foods")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .param("q", "frango"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items.length()").value(1))
                        .andExpect(jsonPath("$.items[0].code").value("PEITO_FRANGO_GRELHADO"))
                        .andExpect(jsonPath("$.items[0].baseNutrients.fiberG").doesNotExist())
                        .andReturn();
        String chickenId = json(foodsRes).get("items").get(0).get("id").asString();

        // 2. Log 50 g chicken (100g -> 165 kcal, 31g protein, fiberG=null) -> 82.50 kcal, 15.50 g
        // protein, fiberG remains null (NEVER 0!)
        MvcResult log1Res =
                mockMvc.perform(
                                post("/api/v1/me/meal-logs")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "date",
                                                                "2026-12-20",
                                                                "mealSlot",
                                                                "LUNCH",
                                                                "foodId",
                                                                chickenId,
                                                                "amount",
                                                                50,
                                                                "unit",
                                                                "GRAM",
                                                                "note",
                                                                "Almoço leve"))))
                        .andExpect(status().isCreated())
                        .andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
                        .andExpect(jsonPath("$.calculatedNutrients.energyKcal").value(82.5))
                        .andExpect(jsonPath("$.calculatedNutrients.proteinG").value(15.5))
                        .andExpect(jsonPath("$.calculatedNutrients.fiberG").doesNotExist())
                        .andExpect(jsonPath("$.missingFields[0]").value("fiberG"))
                        .andReturn();
        String log1Id = json(log1Res).get("id").asString();

        // Regular meal without voluntaryReflection gives 0 XP/GC
        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(0));

        // 3. Log manual meal with voluntaryReflection=true -> awards REFLECTION_RECORDED (+5 XP, +1
        // GC), capped 1/day regardless of macros
        MvcResult log2Res =
                mockMvc.perform(
                                post("/api/v1/me/meal-logs")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "date",
                                                                "2026-12-20",
                                                                "mealSlot",
                                                                "DINNER",
                                                                "foodSnapshot",
                                                                Map.of(
                                                                        "name",
                                                                        "Sopa caseira",
                                                                        "baseUnit",
                                                                        "MILLILITER",
                                                                        "baseAmount",
                                                                        200,
                                                                        "baseNutrients",
                                                                        Map.of(
                                                                                "energyKcal",
                                                                                120,
                                                                                "proteinG",
                                                                                8)),
                                                                "amount",
                                                                300,
                                                                "unit",
                                                                "MILLILITER",
                                                                "voluntaryReflection",
                                                                true))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.calculatedNutrients.energyKcal").value(180.0))
                        .andExpect(jsonPath("$.calculatedNutrients.proteinG").value(12.0))
                        .andReturn();
        String log2Id = json(log2Res).get("id").asString();

        // Second voluntary reflection same day hits daily cap=1 (no extra XP/GC!)
        mockMvc.perform(
                        post("/api/v1/me/meal-logs")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "date",
                                                        "2026-12-20",
                                                        "mealSlot",
                                                        "SNACK",
                                                        "foodId",
                                                        chickenId,
                                                        "amount",
                                                        100,
                                                        "unit",
                                                        "GRAM",
                                                        "voluntaryReflection",
                                                        true))))
                .andExpect(status().isCreated());

        outboxProcessor.processPendingBatch("test-worker");
        mockMvc.perform(
                        get("/api/v1/me/wallet")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.xp").value(5))
                .andExpect(jsonPath("$.availableGc").value(1));

        // 4. PATCH with stale If-Match (412), valid If-Match updates amount & recalculates
        mockMvc.perform(
                        patch("/api/v1/me/meal-logs/" + log1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"99\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":100}"))
                .andExpect(status().isPreconditionFailed());

        mockMvc.perform(
                        patch("/api/v1/me/meal-logs/" + log1Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"0\"")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\":100}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
                .andExpect(jsonPath("$.calculatedNutrients.energyKcal").value(165.0))
                .andExpect(jsonPath("$.calculatedNutrients.proteinG").value(31.0));

        // BOLA: Student B cannot delete Student A's log
        mockMvc.perform(
                        delete("/api/v1/me/meal-logs/" + log2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                                .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isForbidden());

        // Student A deletes log2 (204) -> excluded from summary
        mockMvc.perform(
                        delete("/api/v1/me/meal-logs/" + log2Id)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header(HttpHeaders.IF_MATCH, "\"0\""))
                .andExpect(status().isNoContent());

        // 5. Nutrition summary shows neutral totals + explicit missingFields (fiberG)
        mockMvc.perform(
                        get("/api/v1/me/nutrition-summary")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .param("date", "2026-12-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logCount").value(2))
                .andExpect(jsonPath("$.totals.energyKcal").value(330.0))
                .andExpect(jsonPath("$.totals.proteinG").value(62.0))
                .andExpect(jsonPath("$.totals.fiberG").doesNotExist())
                .andExpect(jsonPath("$.hasIncompleteData").value(true))
                .andExpect(jsonPath("$.missingFields[0]").value("fiberG"))
                .andExpect(jsonPath("$.dietPlansEnabled").value(false));

        // 6. Label Scan: QUARANTINED asset blocked (422), READY image degrades cleanly to
        // MANUAL_REQUIRED (AI OCR off), manual confirm persists private food
        UUID quarantinedId = UUID.randomUUID();
        Instant now = Instant.now();
        mediaAssetRepository.save(
                new MediaAsset(
                        quarantinedId,
                        studentA.id(),
                        AssetKind.IMAGE_EVIDENCE,
                        "2026/12/" + quarantinedId + ".png",
                        "image/png",
                        128L,
                        "b".repeat(64),
                        AssetStatus.QUARANTINED,
                        AssetVisibility.PRIVATE,
                        null,
                        UUID.randomUUID(),
                        null,
                        now,
                        now,
                        null));
        mockMvc.perform(
                        post("/api/v1/me/label-scans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"assetId\":\"" + quarantinedId + "\"}"))
                .andExpect(status().isUnprocessableContent());

        String readyAssetId = uploadLabelPng(tokenA);
        MvcResult scanRes =
                mockMvc.perform(
                                post("/api/v1/me/label-scans")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"assetId\":\"" + readyAssetId + "\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("MANUAL_REQUIRED"))
                        .andExpect(jsonPath("$.providerName").value("manual-fallback"))
                        .andExpect(jsonPath("$.parsedNutrients.energyKcal").doesNotExist())
                        .andReturn();
        String scanId = json(scanRes).get("id").asString();

        // BOLA: Student B cannot inspect Student A's label scan
        mockMvc.perform(
                        get("/api/v1/me/label-scans/" + scanId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Student A manually reviews & confirms label scan
        MvcResult confirmRes =
                mockMvc.perform(
                                post("/api/v1/me/label-scans/" + scanId + "/confirm")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "foodName",
                                                                "Pasta de Amendoim Integral",
                                                                "brand",
                                                                "Marca Teste",
                                                                "baseUnit",
                                                                "GRAM",
                                                                "baseAmount",
                                                                15,
                                                                "confirmedFields",
                                                                Map.of(
                                                                        "energyKcal",
                                                                        90,
                                                                        "proteinG",
                                                                        4.5,
                                                                        "fatG",
                                                                        7.2)))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.scan.status").value("CONFIRMED"))
                        .andExpect(jsonPath("$.confirmedFood.source").value("LABEL_SCAN"))
                        .andExpect(jsonPath("$.confirmedFood.baseNutrients.carbsG").doesNotExist())
                        .andReturn();
        String confirmedFoodId = json(confirmRes).get("confirmedFood").get("id").asString();
        assertThat(confirmedFoodId).isNotBlank();

        // 7. ADR-08 gate OFF blocks diet plan creation (503) and returns dietPlansEnabled=false
        mockMvc.perform(
                        post("/api/v1/nutritionist/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + nutriToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                Map.of(
                                                        "studentId",
                                                        studentA.id().toString(),
                                                        "professionalRegistry",
                                                        "CRN-3 12345",
                                                        "title",
                                                        "Plano Bloqueado",
                                                        "validFrom",
                                                        "2026-12-01",
                                                        "items",
                                                        List.of(
                                                                Map.of(
                                                                        "ordinal",
                                                                        1,
                                                                        "mealSlot",
                                                                        "LUNCH",
                                                                        "foodName",
                                                                        "Arroz",
                                                                        "amount",
                                                                        100,
                                                                        "unit",
                                                                        "GRAM"))))))
                .andExpect(status().isServiceUnavailable());

        mockMvc.perform(
                        get("/api/v1/me/diet-plans")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietPlansEnabled").value(false))
                .andExpect(jsonPath("$.plans.length()").value(0));
    }

    private String uploadLabelPng(String token) throws Exception {
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, 0x228844);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        MvcResult res =
                mockMvc.perform(
                                multipart("/api/v1/assets")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        "label.png",
                                                        "image/png",
                                                        out.toByteArray()))
                                        .param("kind", "IMAGE_EVIDENCE")
                                        .header("Idempotency-Key", UUID.randomUUID().toString())
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("READY"))
                        .andReturn();
        return json(res).get("assetId").asString();
    }

    private Account createAccount(String email, String name, Set<Role> roles) {
        Instant now = Instant.now();
        Account account =
                Account.createActiveWithRoles(
                        UUID.randomUUID(),
                        new EmailAddress(email),
                        name,
                        passwordHasher.hash("StrongPass!2026"),
                        roles,
                        true,
                        now);
        return accountRepository.save(account);
    }

    private String loginMobile(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Client-Transport", "MOBILE")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "email",
                                                                email,
                                                                "password",
                                                                "StrongPass!2026",
                                                                "deviceLabel",
                                                                "Test-Phone"))))
                        .andExpect(status().isOk())
                        .andReturn();
        return json(result).get("accessToken").asString();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
