package io.github.jvpgjava.teamgrando.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.nutrition.adapter.out.ocr.ManualFallbackLabelScanAdapter;
import io.github.jvpgjava.teamgrando.nutrition.application.NutritionFeatureSettings;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.DietPlanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.MealLogRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionConsentPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionFoodRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionMediaPort;
import io.github.jvpgjava.teamgrando.nutrition.application.usecase.NutritionService;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietItem;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NutritionDomainAndApplicationTest {

    private InMemoryFoodRepo foodRepo;
    private InMemoryLabelScanRepo scanRepo;
    private InMemoryMealLogRepo mealRepo;
    private InMemoryDietPlanRepo dietRepo;
    private InMemoryMediaPort mediaPort;
    private InMemoryConsentPort consentPort;
    private List<DomainEventEnvelope> outbox;
    private List<RecordAuditUseCase.RecordAuditCommand> audits;
    private MutableClock clock;

    private UUID studentA;
    private UUID studentB;
    private UUID coachId;
    private UUID nutritionistA;
    private UUID nutritionistB;

    @BeforeEach
    void setUp() {
        foodRepo = new InMemoryFoodRepo();
        scanRepo = new InMemoryLabelScanRepo();
        mealRepo = new InMemoryMealLogRepo();
        dietRepo = new InMemoryDietPlanRepo();
        mediaPort = new InMemoryMediaPort();
        consentPort = new InMemoryConsentPort();
        outbox = new ArrayList<>();
        audits = new ArrayList<>();
        clock = new MutableClock(Instant.parse("2026-12-20T12:00:00Z"));

        studentA = UUID.randomUUID();
        studentB = UUID.randomUUID();
        coachId = UUID.randomUUID();
        nutritionistA = UUID.randomUUID();
        nutritionistB = UUID.randomUUID();
        consentPort.addStudent(studentA, "America/Sao_Paulo");
        consentPort.addStudent(studentB, "UTC");
    }

    private NutritionService createService(
            LabelScanPort scanPort, NutritionFeatureSettings settings) {
        return new NutritionService(
                foodRepo,
                scanRepo,
                mealRepo,
                dietRepo,
                scanPort,
                mediaPort,
                consentPort,
                outbox::add,
                audits::add,
                Supplier::get,
                clock,
                settings);
    }

    @Test
    void proportionalDecimalCalculationsConversionsAndExplicitUnknowns() {
        // 100 g -> 10 g protein, unknown fiber -> 50 g gives 5.00 g protein and NULL fiber
        FoodSnapshot chicken =
                new FoodSnapshot(
                        "Frango grelhado",
                        "Genérico",
                        FoodSource.CATALOG,
                        ServingUnit.GRAM,
                        new BigDecimal("100"),
                        null,
                        new NutrientValues(
                                new BigDecimal("165"),
                                new BigDecimal("31"),
                                BigDecimal.ZERO,
                                new BigDecimal("3.6"),
                                null,
                                new BigDecimal("74")));

        NutrientValues half = chicken.calculateForServing(new BigDecimal("50"), ServingUnit.GRAM);
        assertThat(half.energyKcal()).isEqualByComparingTo("82.50");
        assertThat(half.proteinG()).isEqualByComparingTo("15.50");
        assertThat(half.carbsG()).isEqualByComparingTo("0.00");
        assertThat(half.fatG()).isEqualByComparingTo("1.80");
        assertThat(half.fiberG()).isNull();
        assertThat(half.sodiumMg()).isEqualByComparingTo("37.00");
        assertThat(half.missingFieldNames()).containsExactly("fiberG");
        assertThat(half.hasAnyKnownValue()).isTrue();
        assertThat(NutrientValues.ALL_UNKNOWN.hasAnyKnownValue()).isFalse();

        // Unknown density rejects ml -> g conversion
        assertThatThrownBy(() ->
                        chicken.calculateForServing(new BigDecimal("50"), ServingUnit.MILLILITER))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Incompatible UNIT -> GRAM rejected
        assertThatThrownBy(() -> chicken.calculateForServing(BigDecimal.ONE, ServingUnit.UNIT))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Known density converts g <-> ml accurately
        FoodSnapshot milk =
                new FoodSnapshot(
                        "Leite integral",
                        null,
                        FoodSource.CATALOG,
                        ServingUnit.MILLILITER,
                        new BigDecimal("100"),
                        new BigDecimal("1.0300"),
                        new NutrientValues(
                                new BigDecimal("61"),
                                new BigDecimal("3.2"),
                                new BigDecimal("4.8"),
                                new BigDecimal("3.3"),
                                null,
                                null));
        NutrientValues byGrams = milk.calculateForServing(new BigDecimal("103"), ServingUnit.GRAM);
        assertThat(byGrams.energyKcal()).isEqualByComparingTo("61.00");
        assertThat(byGrams.proteinG()).isEqualByComparingTo("3.20");
        assertThat(byGrams.fiberG()).isNull();

        FoodSnapshot denseOil =
                new FoodSnapshot(
                        "Azeite",
                        null,
                        FoodSource.MANUAL,
                        ServingUnit.GRAM,
                        new BigDecimal("100"),
                        new BigDecimal("0.92"),
                        new NutrientValues(
                                new BigDecimal("884"),
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                new BigDecimal("100"),
                                null,
                                null));
        NutrientValues oil10ml =
                denseOil.calculateForServing(new BigDecimal("10"), ServingUnit.MILLILITER);
        assertThat(oil10ml.fatG()).isEqualByComparingTo("9.20");

        // Negative nutrients, invalid snapshot & meal validations
        assertThatThrownBy(() ->
                        new NutrientValues(new BigDecimal("-1"), null, null, null, null, null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new FoodSnapshot(
                                " ",
                                null,
                                FoodSource.MANUAL,
                                ServingUnit.GRAM,
                                BigDecimal.TEN,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new FoodSnapshot(
                                "X",
                                "b".repeat(121),
                                FoodSource.MANUAL,
                                ServingUnit.GRAM,
                                BigDecimal.TEN,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new FoodSnapshot(
                                "X",
                                null,
                                FoodSource.MANUAL,
                                ServingUnit.GRAM,
                                BigDecimal.ZERO,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new FoodSnapshot(
                                "X",
                                null,
                                FoodSource.MANUAL,
                                ServingUnit.GRAM,
                                BigDecimal.TEN,
                                BigDecimal.ZERO,
                                null))
                .isInstanceOf(NutritionException.class);

        // DietItem & DietPlan domain validations
        Instant now = clock.now();
        assertThatThrownBy(() ->
                        new DietItem(
                                UUID.randomUUID(),
                                0,
                                MealSlot.LUNCH,
                                "Arroz",
                                BigDecimal.TEN,
                                ServingUnit.GRAM,
                                null,
                                null,
                                null,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new DietItem(
                                UUID.randomUUID(),
                                1,
                                MealSlot.LUNCH,
                                " ",
                                BigDecimal.TEN,
                                ServingUnit.GRAM,
                                null,
                                null,
                                null,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        new DietItem(
                                UUID.randomUUID(),
                                1,
                                MealSlot.LUNCH,
                                "Arroz",
                                BigDecimal.ZERO,
                                ServingUnit.GRAM,
                                null,
                                null,
                                null,
                                null,
                                null))
                .isInstanceOf(NutritionException.class);
        DietItem validItem =
                new DietItem(
                        UUID.randomUUID(),
                        1,
                        MealSlot.LUNCH,
                        "Arroz",
                        new BigDecimal("150"),
                        ServingUnit.GRAM,
                        new BigDecimal("186"),
                        new BigDecimal("3.9"),
                        new BigDecimal("38.7"),
                        new BigDecimal("1.5"),
                        "cozido");
        assertThatThrownBy(() ->
                        DietPlan.createDraft(
                                studentA,
                                nutritionistA,
                                " ",
                                "Plano",
                                null,
                                1,
                                LocalDate.of(2026, 12, 1),
                                null,
                                List.of(validItem),
                                now))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        DietPlan.createDraft(
                                studentA,
                                nutritionistA,
                                "CRN-3 1234",
                                "Plano",
                                null,
                                1,
                                LocalDate.of(2026, 12, 10),
                                LocalDate.of(2026, 12, 1),
                                List.of(validItem),
                                now))
                .isInstanceOf(NutritionException.class);
        assertThatThrownBy(() ->
                        DietPlan.createDraft(
                                studentA,
                                nutritionistA,
                                "CRN-3 1234",
                                "Plano",
                                null,
                                1,
                                LocalDate.of(2026, 12, 1),
                                null,
                                List.of(),
                                now))
                .isInstanceOf(NutritionException.class);
    }

    @Test
    void diaryCrudSummaryReflectionOutboxLabelScanFallbackAndManualConfirmation() {
        NutritionService service =
                createService(
                        new ManualFallbackLabelScanAdapter(),
                        new NutritionFeatureSettings(false, false));

        // Seed 2 catalog foods
        NutritionFood oats =
                foodRepo.insert(
                        new NutritionFood(
                                UUID.randomUUID(),
                                "OATS",
                                new FoodSnapshot(
                                        "Aveia em flocos",
                                        "Genérico",
                                        FoodSource.CATALOG,
                                        ServingUnit.GRAM,
                                        new BigDecimal("100"),
                                        null,
                                        new NutrientValues(
                                                new BigDecimal("389"),
                                                new BigDecimal("16.9"),
                                                new BigDecimal("66.3"),
                                                new BigDecimal("6.9"),
                                                new BigDecimal("10.6"),
                                                new BigDecimal("2"))),
                                null,
                                clock.now(),
                                clock.now()));
        foodRepo.insert(
                new NutritionFood(
                        UUID.randomUUID(),
                        "CHICKEN",
                        new FoodSnapshot(
                                "Peito de frango",
                                "Genérico",
                                FoodSource.CATALOG,
                                ServingUnit.GRAM,
                                new BigDecimal("100"),
                                null,
                                new NutrientValues(
                                        new BigDecimal("165"),
                                        new BigDecimal("31"),
                                        BigDecimal.ZERO,
                                        new BigDecimal("3.6"),
                                        null,
                                        new BigDecimal("74"))),
                        null,
                        clock.now(),
                        clock.now()));

        // Search foods pagination & invalid cursor
        NutritionUseCase.FoodPageResult fPage1 =
                service.searchFoods(new NutritionUseCase.SearchFoodsQuery(studentA, null, null, 1));
        assertThat(fPage1.items()).hasSize(1);
        assertThat(fPage1.hasMore()).isTrue();
        NutritionUseCase.FoodPageResult fPage2 =
                service.searchFoods(
                        new NutritionUseCase.SearchFoodsQuery(
                                studentA, null, fPage1.nextCursor(), 0));
        assertThat(fPage2.items()).hasSize(1);
        assertThatThrownBy(() ->
                        service.searchFoods(
                                new NutritionUseCase.SearchFoodsQuery(studentA, null, "bad!", 10)))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        // Empty day summary
        NutritionUseCase.NutritionSummaryView emptySummary =
                service.getMyNutritionSummary(studentA, LocalDate.of(2026, 12, 20));
        assertThat(emptySummary.logCount()).isZero();
        assertThat(emptySummary.hasIncompleteData()).isFalse();
        assertThat(emptySummary.totals().energyKcal()).isNull();

        // Create meal log without food or snapshot fails 422
        assertThatThrownBy(() ->
                        service.createMealLog(
                                new NutritionUseCase.CreateMealLogCommand(
                                        studentA,
                                        LocalDate.of(2026, 12, 20),
                                        null,
                                        MealSlot.BREAKFAST,
                                        null,
                                        null,
                                        BigDecimal.TEN,
                                        ServingUnit.GRAM,
                                        null,
                                        false,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Create meal log from catalog (no reflection -> no ReflectionRecorded.v1 event)
        MealLog log1 =
                service.createMealLog(
                        new NutritionUseCase.CreateMealLogCommand(
                                studentA,
                                LocalDate.of(2026, 12, 20),
                                "America/Sao_Paulo",
                                MealSlot.BREAKFAST,
                                oats.id(),
                                null,
                                new BigDecimal("50"),
                                ServingUnit.GRAM,
                                "Com banana",
                                false,
                                "t-1"));
        assertThat(log1.calculatedNutrients().energyKcal()).isEqualByComparingTo("194.50");
        assertThat(outbox).isEmpty();

        // Create manual meal log with missing fiber + voluntaryReflection=true -> emits
        // ReflectionRecorded.v1 without macros/calories in payload
        clock.advance(10);
        MealLog log2 =
                service.createMealLog(
                        new NutritionUseCase.CreateMealLogCommand(
                                studentA,
                                LocalDate.of(2026, 12, 20),
                                null,
                                MealSlot.LUNCH,
                                null,
                                new FoodSnapshot(
                                        "Prato caseiro",
                                        null,
                                        FoodSource.MANUAL,
                                        ServingUnit.GRAM,
                                        new BigDecimal("100"),
                                        null,
                                        new NutrientValues(
                                                new BigDecimal("200"),
                                                new BigDecimal("15"),
                                                new BigDecimal("20"),
                                                new BigDecimal("6"),
                                                null,
                                                null)),
                                new BigDecimal("150"),
                                ServingUnit.GRAM,
                                "Refeição tranquila",
                                true,
                                "t-2"));
        assertThat(outbox).hasSize(1);
        assertThat(outbox.getFirst().type()).isEqualTo("ReflectionRecorded.v1");
        assertThat(outbox.getFirst().payload())
                .containsOnlyKeys("studentId", "logId", "occurredAt");

        // Summary sums known values and reports missingFields=["fiberG", "sodiumMg"]
        NutritionUseCase.NutritionSummaryView summary =
                service.getMyNutritionSummary(studentA, LocalDate.of(2026, 12, 20));
        assertThat(summary.logCount()).isEqualTo(2);
        assertThat(summary.totals().energyKcal()).isEqualByComparingTo("494.50");
        assertThat(summary.hasIncompleteData()).isTrue();
        assertThat(summary.missingFields()).containsExactly("fiberG", "sodiumMg");

        // Update meal log: BOLA & stale version & valid recalculation
        assertThatThrownBy(() ->
                        service.updateMealLog(
                                new NutritionUseCase.UpdateMealLogCommand(
                                        studentB,
                                        log1.id(),
                                        null,
                                        null,
                                        new BigDecimal("80"),
                                        null,
                                        null,
                                        false,
                                        0L,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.updateMealLog(
                                new NutritionUseCase.UpdateMealLogCommand(
                                        studentA,
                                        log1.id(),
                                        null,
                                        null,
                                        new BigDecimal("80"),
                                        null,
                                        null,
                                        false,
                                        9L,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.STALE_VERSION);
        MealLog updated =
                service.updateMealLog(
                        new NutritionUseCase.UpdateMealLogCommand(
                                studentA,
                                log1.id(),
                                null,
                                MealSlot.SNACK,
                                new BigDecimal("100"),
                                ServingUnit.GRAM,
                                null,
                                true,
                                0L,
                                "t-u"));
        assertThat(updated.calculatedNutrients().energyKcal()).isEqualByComparingTo("389.00");
        assertThat(updated.note()).isNull();

        // List pagination
        NutritionUseCase.MealLogPageResult logsPage =
                service.listMyMealLogs(
                        new NutritionUseCase.ListMealLogsQuery(studentA, null, null, null, 1));
        assertThat(logsPage.hasMore()).isTrue();
        assertThat(
                        service.listMyMealLogs(
                                        new NutritionUseCase.ListMealLogsQuery(
                                                studentA, null, null, logsPage.nextCursor(), 5))
                                .items())
                .hasSize(1);

        // Delete meal log & confirm exclusion from summary
        service.deleteMealLog(
                new NutritionUseCase.DeleteMealLogCommand(studentA, log2.id(), 0L, "t-del"));
        assertThat(service.getMyNutritionSummary(studentA, LocalDate.of(2026, 12, 20)).logCount())
                .isEqualTo(1);

        // Label scan: media checks + AI unavailable fallback + manual confirmation + BOLA
        UUID foreignAsset = UUID.randomUUID();
        UUID notReadyAsset = UUID.randomUUID();
        UUID readyImg = UUID.randomUUID();
        mediaPort.put(
                new NutritionMediaPort.MediaInfo(foreignAsset, studentB, "READY", "image/png"));
        mediaPort.put(
                new NutritionMediaPort.MediaInfo(
                        notReadyAsset, studentA, "QUARANTINED", "image/png"));
        mediaPort.put(new NutritionMediaPort.MediaInfo(readyImg, studentA, "READY", "image/png"));

        assertThatThrownBy(() ->
                        service.createLabelScan(
                                new NutritionUseCase.CreateLabelScanCommand(
                                        studentA, foreignAsset, UUID.randomUUID(), "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.createLabelScan(
                                new NutritionUseCase.CreateLabelScanCommand(
                                        studentA, notReadyAsset, UUID.randomUUID(), "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Even when AI OCR flag is enabled and adapter throws, diary degrades safely to
        // MANUAL_REQUIRED
        NutritionService aiFailingService =
                createService(
                        (assetId, mime) -> {
                            throw new IllegalStateException("AI provider down");
                        },
                        new NutritionFeatureSettings(false, true));
        UUID scanIdem = UUID.randomUUID();
        LabelScan scan =
                aiFailingService.createLabelScan(
                        new NutritionUseCase.CreateLabelScanCommand(
                                studentA, readyImg, scanIdem, "t-scan"));
        assertThat(scan.status()).isEqualTo(LabelScanStatus.MANUAL_REQUIRED);
        assertThat(scan.providerName()).isEqualTo("ai-unavailable");
        assertThat(scan.parsedNutrients()).isEqualTo(NutrientValues.ALL_UNKNOWN);

        // Idempotent replay
        assertThat(
                        aiFailingService
                                .createLabelScan(
                                        new NutritionUseCase.CreateLabelScanCommand(
                                                studentA, readyImg, scanIdem, "t-scan"))
                                .id())
                .isEqualTo(scan.id());

        // BOLA on getMyLabelScan & confirmLabelScan
        assertThatThrownBy(() -> service.getMyLabelScan(studentB, scan.id()))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        UUID confirmIdem = UUID.randomUUID();
        NutritionUseCase.ConfirmLabelScanResult confirmed =
                service.confirmLabelScan(
                        new NutritionUseCase.ConfirmLabelScanCommand(
                                studentA,
                                scan.id(),
                                "Iogurte Natural",
                                "Marca X",
                                ServingUnit.GRAM,
                                new BigDecimal("170"),
                                null,
                                new NutrientValues(
                                        new BigDecimal("120"),
                                        new BigDecimal("7"),
                                        new BigDecimal("9"),
                                        new BigDecimal("6"),
                                        null,
                                        new BigDecimal("85")),
                                confirmIdem,
                                "t-conf"));
        assertThat(confirmed.scan().status()).isEqualTo(LabelScanStatus.CONFIRMED);
        assertThat(confirmed.confirmedFood().source()).isEqualTo(FoodSource.LABEL_SCAN);
        // Replay confirmation idempotent
        assertThat(
                        service.confirmLabelScan(
                                        new NutritionUseCase.ConfirmLabelScanCommand(
                                                studentA,
                                                scan.id(),
                                                "Iogurte Natural",
                                                "Marca X",
                                                ServingUnit.GRAM,
                                                new BigDecimal("170"),
                                                null,
                                                NutrientValues.ALL_UNKNOWN,
                                                confirmIdem,
                                                "t-conf"))
                                .confirmedFood()
                                .id())
                .isEqualTo(confirmed.confirmedFood().id());

        // Student B cannot log Student A's private label food
        assertThatThrownBy(() ->
                        service.createMealLog(
                                new NutritionUseCase.CreateMealLogCommand(
                                        studentB,
                                        LocalDate.of(2026, 12, 20),
                                        "UTC",
                                        MealSlot.SNACK,
                                        confirmed.confirmedFood().id(),
                                        null,
                                        new BigDecimal("170"),
                                        ServingUnit.GRAM,
                                        null,
                                        false,
                                        "t-hack")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void dietPlanAdr08GateNutritionistOnlyAndConsentRevocation() {
        NutritionUseCase.Actor coachActor =
                new NutritionUseCase.Actor(coachId, Set.of("COACH"), false);
        NutritionUseCase.Actor nutriAActor =
                new NutritionUseCase.Actor(nutritionistA, Set.of("NUTRITIONIST"), false);
        NutritionUseCase.Actor nutriBActor =
                new NutritionUseCase.Actor(nutritionistB, Set.of("NUTRITIONIST"), false);

        List<NutritionUseCase.DietItemInput> items =
                List.of(
                        new NutritionUseCase.DietItemInput(
                                1,
                                MealSlot.BREAKFAST,
                                "Aveia com frutas",
                                new BigDecimal("60"),
                                ServingUnit.GRAM,
                                new BigDecimal("233.40"),
                                new BigDecimal("10.14"),
                                new BigDecimal("39.78"),
                                new BigDecimal("4.14"),
                                null));

        // 1. Flag OFF -> 503 SERVICE_UNAVAILABLE
        NutritionService gateOff =
                createService(
                        new ManualFallbackLabelScanAdapter(),
                        new NutritionFeatureSettings(false, false));
        assertThatThrownBy(() ->
                        gateOff.createDietPlanDraft(
                                new NutritionUseCase.CreateDietPlanCommand(
                                        nutriAActor,
                                        studentA,
                                        "CRN-3 12345",
                                        "Plano 1",
                                        null,
                                        LocalDate.of(2026, 12, 1),
                                        null,
                                        items,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
        assertThat(gateOff.listMyDietPlans(studentA).dietPlansEnabled()).isFalse();

        // 2. Flag ON -> Coach blocked 403, Nutritionist without student consent blocked 403
        NutritionService gateOn =
                createService(
                        new ManualFallbackLabelScanAdapter(),
                        new NutritionFeatureSettings(true, false));
        assertThatThrownBy(() ->
                        gateOn.createDietPlanDraft(
                                new NutritionUseCase.CreateDietPlanCommand(
                                        coachActor,
                                        studentA,
                                        "CREF 999",
                                        "Plano Coach",
                                        null,
                                        LocalDate.of(2026, 12, 1),
                                        null,
                                        items,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() ->
                        gateOn.createDietPlanDraft(
                                new NutritionUseCase.CreateDietPlanCommand(
                                        nutriAActor,
                                        studentA,
                                        "CRN-3 12345",
                                        "Sem consentimento",
                                        null,
                                        LocalDate.of(2026, 12, 1),
                                        null,
                                        items,
                                        "t")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Grant consent -> draft + publish idempotent
        consentPort.setHealthConsent(studentA, true);
        DietPlan draft =
                gateOn.createDietPlanDraft(
                        new NutritionUseCase.CreateDietPlanCommand(
                                nutriAActor,
                                studentA,
                                "CRN-3 12345",
                                "Plano Base",
                                "Orientação equilibrada",
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 12, 31),
                                items,
                                "t-d1"));
        assertThat(draft.status()).isEqualTo(DietPlanStatus.DRAFT);
        assertThat(draft.versionNumber()).isEqualTo(1);

        // Other nutritionist cannot publish draft
        assertThatThrownBy(() ->
                        gateOn.publishDietPlan(
                                new NutritionUseCase.PublishDietPlanCommand(
                                        nutriBActor, draft.id(), UUID.randomUUID(), "t-hack")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        UUID pubKey = UUID.randomUUID();
        DietPlan published =
                gateOn.publishDietPlan(
                        new NutritionUseCase.PublishDietPlanCommand(
                                nutriAActor, draft.id(), pubKey, "t-pub"));
        assertThat(published.status()).isEqualTo(DietPlanStatus.PUBLISHED);
        // Idempotent replay
        assertThat(
                        gateOn.publishDietPlan(
                                        new NutritionUseCase.PublishDietPlanCommand(
                                                nutriAActor, draft.id(), pubKey, "t-pub-2"))
                                .status())
                .isEqualTo(DietPlanStatus.PUBLISHED);
        // Publishing again with different key -> CONFLICT
        assertThatThrownBy(() ->
                        gateOn.publishDietPlan(
                                new NutritionUseCase.PublishDietPlanCommand(
                                        nutriAActor, draft.id(), UUID.randomUUID(), "t-dup")))
                .isInstanceOf(NutritionException.class)
                .extracting(e -> ((NutritionException) e).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);

        // Student A sees published diet plan & neutral reference in summary; Student B does not
        assertThat(gateOn.listMyDietPlans(studentA).plans()).hasSize(1);
        assertThat(gateOn.listMyDietPlans(studentB).plans()).isEmpty();
        assertThat(
                        gateOn.getMyNutritionSummary(studentA, LocalDate.of(2026, 12, 20))
                                .activeDietPlanReference())
                .isNotNull();

        // Student A revokes consent -> shared diet plans immediately hidden
        consentPort.setHealthConsent(studentA, false);
        NutritionUseCase.DietPlansView afterRevoke = gateOn.listMyDietPlans(studentA);
        assertThat(afterRevoke.healthDataSharingGranted()).isFalse();
        assertThat(afterRevoke.plans()).isEmpty();
        assertThat(
                        gateOn.getMyNutritionSummary(studentA, LocalDate.of(2026, 12, 20))
                                .activeDietPlanReference())
                .isNull();
    }

    private static final class MutableClock implements TimeProvider {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(long seconds) {
            this.current = current.plusSeconds(seconds);
        }

        @Override
        public Instant now() {
            return current;
        }
    }

    private static final class InMemoryFoodRepo implements NutritionFoodRepository {
        private final Map<UUID, NutritionFood> store = new HashMap<>();

        @Override
        public Optional<NutritionFood> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<NutritionFood> searchPage(
                UUID requesterId,
                String query,
                String cursorName,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(f -> f.createdBy() == null || f.createdBy().equals(requesterId))
                    .filter(f ->
                            query == null || f.name().toLowerCase().contains(query.toLowerCase()))
                    .filter(f ->
                            cursorName == null
                                    || f.name().compareToIgnoreCase(cursorName) > 0
                                    || (f.name().compareToIgnoreCase(cursorName) == 0
                                            && f.id().compareTo(cursorId) > 0))
                    .sorted(
                            Comparator.comparing(NutritionFood::name, String.CASE_INSENSITIVE_ORDER)
                                    .thenComparing(NutritionFood::id))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public NutritionFood insert(NutritionFood food) {
            store.put(food.id(), food);
            return food;
        }
    }

    private static final class InMemoryLabelScanRepo implements LabelScanRepository {
        private final Map<UUID, LabelScan> store = new HashMap<>();

        @Override
        public Optional<LabelScan> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<LabelScan> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public Optional<LabelScan> findByStudentAndIdempotencyKey(
                UUID studentId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(s ->
                            s.studentId().equals(studentId)
                                    && s.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public LabelScan insert(LabelScan scan) {
            store.put(scan.id(), scan);
            return scan;
        }

        @Override
        public LabelScan update(LabelScan scan) {
            store.put(scan.id(), scan);
            return scan;
        }
    }

    private static final class InMemoryMealLogRepo implements MealLogRepository {
        private final Map<UUID, MealLog> store = new HashMap<>();

        @Override
        public Optional<MealLog> findActiveById(UUID id) {
            return Optional.ofNullable(store.get(id)).filter(m -> m.deletedAt() == null);
        }

        @Override
        public List<MealLog> findActiveByStudentPage(
                UUID studentId,
                LocalDate fromDate,
                LocalDate toDate,
                Instant cursorCreatedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(m -> m.deletedAt() == null && m.studentId().equals(studentId))
                    .filter(m -> fromDate == null || !m.localDate().isBefore(fromDate))
                    .filter(m -> toDate == null || !m.localDate().isAfter(toDate))
                    .filter(m ->
                            cursorCreatedAt == null
                                    || m.createdAt().isBefore(cursorCreatedAt)
                                    || (m.createdAt().equals(cursorCreatedAt)
                                            && m.id().compareTo(cursorId) < 0))
                    .sorted(
                            Comparator.comparing(MealLog::createdAt)
                                    .reversed()
                                    .thenComparing(MealLog::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public List<MealLog> findActiveByStudentAndDate(UUID studentId, LocalDate date) {
            return store.values().stream()
                    .filter(m ->
                            m.deletedAt() == null
                                    && m.studentId().equals(studentId)
                                    && m.localDate().equals(date))
                    .toList();
        }

        @Override
        public MealLog insert(MealLog log) {
            store.put(log.id(), log);
            return log;
        }

        @Override
        public MealLog updateCheckingVersion(MealLog log, long expectedVersion) {
            log.setVersion(expectedVersion + 1);
            store.put(log.id(), log);
            return log;
        }
    }

    private static final class InMemoryDietPlanRepo implements DietPlanRepository {
        private final Map<UUID, DietPlan> store = new HashMap<>();

        @Override
        public Optional<DietPlan> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<DietPlan> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public int nextVersionNumber(UUID studentId) {
            return store.values().stream()
                            .filter(p -> p.studentId().equals(studentId))
                            .mapToInt(DietPlan::versionNumber)
                            .max()
                            .orElse(0)
                    + 1;
        }

        @Override
        public List<DietPlan> findPublishedByStudent(UUID studentId) {
            return store.values().stream()
                    .filter(p ->
                            p.studentId().equals(studentId)
                                    && p.status() == DietPlanStatus.PUBLISHED)
                    .sorted(Comparator.comparingInt(DietPlan::versionNumber).reversed())
                    .toList();
        }

        @Override
        public DietPlan insert(DietPlan plan) {
            store.put(plan.id(), plan);
            return plan;
        }

        @Override
        public DietPlan update(DietPlan plan) {
            plan.setVersion(plan.version() + 1);
            store.put(plan.id(), plan);
            return plan;
        }
    }

    private static final class InMemoryMediaPort implements NutritionMediaPort {
        private final Map<UUID, MediaInfo> assets = new HashMap<>();

        void put(MediaInfo info) {
            assets.put(info.id(), info);
        }

        @Override
        public Optional<MediaInfo> findById(UUID assetId) {
            return Optional.ofNullable(assets.get(assetId));
        }
    }

    private static final class InMemoryConsentPort implements NutritionConsentPort {
        private final Map<UUID, String> students = new HashMap<>();
        private final Set<UUID> healthConsented = new HashSet<>();

        void addStudent(UUID id, String tz) {
            students.put(id, tz);
        }

        void setHealthConsent(UUID id, boolean granted) {
            if (granted) {
                healthConsented.add(id);
            } else {
                healthConsented.remove(id);
            }
        }

        @Override
        public boolean hasActiveHealthDataSharingConsent(UUID studentId) {
            return healthConsented.contains(studentId);
        }

        @Override
        public boolean studentExists(UUID studentId) {
            return students.containsKey(studentId);
        }

        @Override
        public Optional<String> findAccountTimezone(UUID accountId) {
            return Optional.ofNullable(students.get(accountId));
        }
    }
}
