package io.github.jvpgjava.teamgrando.nutrition.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.nutrition.application.NutritionFeatureSettings;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.DietPlanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.MealLogRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionConsentPort;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionFoodRepository;
import io.github.jvpgjava.teamgrando.nutrition.application.port.out.NutritionMediaPort;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietItem;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class NutritionService implements NutritionUseCase {

    private static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";

    private final NutritionFoodRepository foodRepository;
    private final LabelScanRepository labelScanRepository;
    private final MealLogRepository mealLogRepository;
    private final DietPlanRepository dietPlanRepository;
    private final LabelScanPort labelScanPort;
    private final NutritionMediaPort mediaPort;
    private final NutritionConsentPort consentPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final NutritionFeatureSettings featureSettings;

    public NutritionService(
            NutritionFoodRepository foodRepository,
            LabelScanRepository labelScanRepository,
            MealLogRepository mealLogRepository,
            DietPlanRepository dietPlanRepository,
            LabelScanPort labelScanPort,
            NutritionMediaPort mediaPort,
            NutritionConsentPort consentPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            NutritionFeatureSettings featureSettings) {
        this.foodRepository = foodRepository;
        this.labelScanRepository = labelScanRepository;
        this.mealLogRepository = mealLogRepository;
        this.dietPlanRepository = dietPlanRepository;
        this.labelScanPort = labelScanPort;
        this.mediaPort = mediaPort;
        this.consentPort = consentPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.featureSettings = featureSettings;
    }

    @Override
    public FoodPageResult searchFoods(SearchFoodsQuery query) {
        int limit = normalizeLimit(query.limit());
        DecodedNameCursor cursor = decodeNameCursor(query.cursor());
        String cleanQuery =
                query.query() != null && !query.query().isBlank() ? query.query().trim() : null;
        List<NutritionFood> fetched =
                foodRepository.searchPage(
                        query.requesterId(),
                        cleanQuery,
                        cursor != null ? cursor.name() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<NutritionFood> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeNameCursor(page.getLast().name(), page.getLast().id()) : null;
        return new FoodPageResult(List.copyOf(page), nextCursor, hasMore);
    }

    @Override
    public MealLogPageResult listMyMealLogs(ListMealLogsQuery query) {
        int limit = normalizeLimit(query.limit());
        DecodedTsCursor cursor = decodeTsCursor(query.cursor());
        List<MealLog> fetched =
                mealLogRepository.findActiveByStudentPage(
                        query.studentId(),
                        query.fromDate(),
                        query.toDate(),
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<MealLog> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeTsCursor(page.getLast().createdAt(), page.getLast().id()) : null;
        return new MealLogPageResult(List.copyOf(page), nextCursor, hasMore);
    }

    @Override
    public MealLog createMealLog(CreateMealLogCommand command) {
        if (command.foodId() == null && command.manualSnapshot() == null) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Informe um foodId do catálogo ou um foodSnapshot manual.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            FoodSnapshot snapshot;
            UUID resolvedFoodId = command.foodId();
            if (resolvedFoodId != null) {
                NutritionFood food =
                        foodRepository
                                .findById(resolvedFoodId)
                                .orElseThrow(() ->
                                        new NutritionException(
                                                ErrorCode.RESOURCE_NOT_FOUND,
                                                "Alimento não encontrado."));
                if (food.createdBy() != null && !food.createdBy().equals(command.studentId())) {
                    throw new NutritionException(
                            ErrorCode.FORBIDDEN, "Você não possui acesso a este alimento privado.");
                }
                snapshot = food.snapshot();
            } else {
                snapshot = command.manualSnapshot();
            }

            String timezone = resolveTimezone(command.timezone(), command.studentId());
            MealLog log =
                    MealLog.create(
                            command.studentId(),
                            command.localDate(),
                            timezone,
                            command.mealSlot(),
                            resolvedFoodId,
                            snapshot,
                            command.consumedAmount(),
                            command.consumedUnit(),
                            command.note(),
                            command.voluntaryReflection(),
                            now);
            MealLog saved = mealLogRepository.insert(log);

            if (saved.voluntaryReflection()) {
                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "ReflectionRecorded.v1",
                                1,
                                saved.id(),
                                now,
                                command.traceId() != null ? command.traceId() : "nutrition",
                                Map.of(
                                        "studentId", saved.studentId().toString(),
                                        "logId", saved.id().toString(),
                                        "occurredAt", saved.createdAt().toString())));
            }
            return saved;
        });
    }

    @Override
    public MealLog updateMealLog(UpdateMealLogCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            MealLog log =
                    mealLogRepository
                            .findActiveById(command.mealLogId())
                            .orElseThrow(() ->
                                    new NutritionException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Registro alimentar não encontrado."));
            if (!log.studentId().equals(command.studentId())) {
                throw new NutritionException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para editar este registro alimentar.");
            }
            if (log.version() != command.expectedVersion()) {
                throw new NutritionException(
                        ErrorCode.STALE_VERSION,
                        "Versão do registro alimentar desatualizada. Recarregue antes de salvar.");
            }
            log.update(
                    command.localDate(),
                    command.mealSlot(),
                    command.consumedAmount(),
                    command.consumedUnit(),
                    command.note(),
                    command.clearNote(),
                    now);
            return mealLogRepository.updateCheckingVersion(log, command.expectedVersion());
        });
    }

    @Override
    public void deleteMealLog(DeleteMealLogCommand command) {
        Instant now = timeProvider.now();
        transactionPort.executeInTransaction(() -> {
            MealLog log =
                    mealLogRepository
                            .findActiveById(command.mealLogId())
                            .orElseThrow(() ->
                                    new NutritionException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Registro alimentar não encontrado."));
            if (!log.studentId().equals(command.studentId())) {
                throw new NutritionException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para remover este registro alimentar.");
            }
            if (log.version() != command.expectedVersion()) {
                throw new NutritionException(
                        ErrorCode.STALE_VERSION,
                        "Versão do registro alimentar desatualizada. Recarregue antes de excluir.");
            }
            log.markDeleted(now);
            mealLogRepository.updateCheckingVersion(log, command.expectedVersion());
            return null;
        });
    }

    @Override
    public NutritionSummaryView getMyNutritionSummary(UUID studentId, LocalDate date) {
        String tz = resolveTimezone(null, studentId);
        LocalDate targetDate =
                date != null ? date : timeProvider.now().atZone(ZoneId.of(tz)).toLocalDate();
        List<MealLog> logs = mealLogRepository.findActiveByStudentAndDate(studentId, targetDate);

        if (logs.isEmpty()) {
            return new NutritionSummaryView(
                    targetDate,
                    0,
                    NutrientValues.ALL_UNKNOWN,
                    List.of(),
                    false,
                    featureSettings.dietPlansEnabled(),
                    resolveActiveDietReference(studentId, targetDate));
        }

        BigDecimal energySum = null;
        BigDecimal proteinSum = null;
        BigDecimal carbsSum = null;
        BigDecimal fatSum = null;
        BigDecimal fiberSum = null;
        BigDecimal sodiumSum = null;
        boolean energyMissing = false;
        boolean proteinMissing = false;
        boolean carbsMissing = false;
        boolean fatMissing = false;
        boolean fiberMissing = false;
        boolean sodiumMissing = false;

        for (MealLog log : logs) {
            NutrientValues n = log.calculatedNutrients();
            if (n.energyKcal() == null) {
                energyMissing = true;
            } else {
                energySum = addNullable(energySum, n.energyKcal());
            }
            if (n.proteinG() == null) {
                proteinMissing = true;
            } else {
                proteinSum = addNullable(proteinSum, n.proteinG());
            }
            if (n.carbsG() == null) {
                carbsMissing = true;
            } else {
                carbsSum = addNullable(carbsSum, n.carbsG());
            }
            if (n.fatG() == null) {
                fatMissing = true;
            } else {
                fatSum = addNullable(fatSum, n.fatG());
            }
            if (n.fiberG() == null) {
                fiberMissing = true;
            } else {
                fiberSum = addNullable(fiberSum, n.fiberG());
            }
            if (n.sodiumMg() == null) {
                sodiumMissing = true;
            } else {
                sodiumSum = addNullable(sodiumSum, n.sodiumMg());
            }
        }

        List<String> missingFields = new ArrayList<>();
        if (energyMissing) {
            missingFields.add("energyKcal");
        }
        if (proteinMissing) {
            missingFields.add("proteinG");
        }
        if (carbsMissing) {
            missingFields.add("carbsG");
        }
        if (fatMissing) {
            missingFields.add("fatG");
        }
        if (fiberMissing) {
            missingFields.add("fiberG");
        }
        if (sodiumMissing) {
            missingFields.add("sodiumMg");
        }

        NutrientValues totals =
                new NutrientValues(
                        scale2(energySum),
                        scale2(proteinSum),
                        scale2(carbsSum),
                        scale2(fatSum),
                        scale2(fiberSum),
                        scale2(sodiumSum));

        return new NutritionSummaryView(
                targetDate,
                logs.size(),
                totals,
                List.copyOf(missingFields),
                !missingFields.isEmpty(),
                featureSettings.dietPlansEnabled(),
                resolveActiveDietReference(studentId, targetDate));
    }

    @Override
    public LabelScan createLabelScan(CreateLabelScanCommand command) {
        if (command.idempotencyKey() == null) {
            throw new NutritionException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para escaneamento de rótulo.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Optional<LabelScan> existing =
                    labelScanRepository.findByStudentAndIdempotencyKey(
                            command.studentId(), command.idempotencyKey());
            if (existing.isPresent()) {
                return existing.get();
            }

            String mimeType = null;
            if (command.assetId() != null) {
                NutritionMediaPort.MediaInfo media =
                        mediaPort
                                .findById(command.assetId())
                                .orElseThrow(() ->
                                        new NutritionException(
                                                ErrorCode.UNPROCESSABLE_ENTITY,
                                                "Imagem de rótulo não encontrada."));
                if (!media.ownerId().equals(command.studentId())) {
                    throw new NutritionException(
                            ErrorCode.FORBIDDEN,
                            "Imagem de rótulo deve pertencer ao aluno titular.");
                }
                if (!media.isReadyImage()) {
                    throw new NutritionException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Somente imagens verificadas (READY) podem ser usadas em rótulos.");
                }
                mimeType = media.mimeType();
            }

            LabelScanPort.ScanOutcome outcome;
            if (command.assetId() == null || !featureSettings.aiLabelOcrEnabled()) {
                outcome = LabelScanPort.ScanOutcome.manualRequired("manual-fallback");
            } else {
                try {
                    LabelScanPort.ScanOutcome candidate =
                            labelScanPort.analyzeLabel(command.assetId(), mimeType);
                    outcome =
                            candidate != null
                                    ? candidate
                                    : LabelScanPort.ScanOutcome.manualRequired("ai-unavailable");
                } catch (RuntimeException ex) {
                    outcome = LabelScanPort.ScanOutcome.manualRequired("ai-unavailable");
                }
            }

            LabelScanStatus initialStatus =
                    outcome.status() == LabelScanStatus.PARSED_UNCONFIRMED
                            ? LabelScanStatus.PARSED_UNCONFIRMED
                            : LabelScanStatus.MANUAL_REQUIRED;

            LabelScan scan =
                    new LabelScan(
                            UUID.randomUUID(),
                            command.studentId(),
                            command.assetId(),
                            initialStatus,
                            outcome.providerName(),
                            outcome.parsedFoodName(),
                            outcome.parsedBrand(),
                            outcome.parsedBaseUnit(),
                            outcome.parsedBaseAmount(),
                            outcome.parsedDensityGPerMl(),
                            outcome.parsedNutrients(),
                            outcome.confidence(),
                            null,
                            command.idempotencyKey(),
                            null,
                            now,
                            null,
                            now);
            return labelScanRepository.insert(scan);
        });
    }

    @Override
    public LabelScan getMyLabelScan(UUID studentId, UUID scanId) {
        LabelScan scan =
                labelScanRepository
                        .findById(scanId)
                        .orElseThrow(() ->
                                new NutritionException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Escaneamento de rótulo não encontrado."));
        if (!scan.studentId().equals(studentId)) {
            throw new NutritionException(
                    ErrorCode.FORBIDDEN,
                    "Você não possui permissão para acessar este escaneamento de rótulo.");
        }
        return scan;
    }

    @Override
    public ConfirmLabelScanResult confirmLabelScan(ConfirmLabelScanCommand command) {
        if (command.idempotencyKey() == null) {
            throw new NutritionException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para confirmar rótulo.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            LabelScan scan =
                    labelScanRepository
                            .findByIdForUpdate(command.scanId())
                            .orElseThrow(() ->
                                    new NutritionException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Escaneamento de rótulo não encontrado."));
            if (!scan.studentId().equals(command.studentId())) {
                throw new NutritionException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para confirmar este escaneamento de rótulo.");
            }
            if (scan.status() == LabelScanStatus.CONFIRMED
                    && command.idempotencyKey().equals(scan.confirmIdempotencyKey())
                    && scan.confirmedFoodId() != null) {
                NutritionFood existingFood =
                        foodRepository
                                .findById(scan.confirmedFoodId())
                                .orElseThrow(() ->
                                        new NutritionException(
                                                ErrorCode.RESOURCE_NOT_FOUND,
                                                "Alimento confirmado não encontrado."));
                return new ConfirmLabelScanResult(scan, existingFood);
            }

            FoodSource source = scan.assetId() != null ? FoodSource.LABEL_SCAN : FoodSource.MANUAL;
            FoodSnapshot confirmedSnapshot =
                    new FoodSnapshot(
                            command.foodName(),
                            command.brand(),
                            source,
                            command.baseUnit(),
                            command.baseAmount(),
                            command.densityGPerMl(),
                            command.confirmedNutrients());

            NutritionFood food =
                    NutritionFood.createFromConfirmedScan(
                            confirmedSnapshot, command.studentId(), now);
            NutritionFood savedFood = foodRepository.insert(food);

            scan.markConfirmed(savedFood.id(), command.idempotencyKey(), now);
            LabelScan updatedScan = labelScanRepository.update(scan);

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "NUTRITION_LABEL_SCAN_CONFIRMED",
                            "NUTRITION_LABEL_SCAN",
                            updatedScan.id().toString(),
                            AuditOutcome.SUCCESS,
                            "food=" + savedFood.id(),
                            command.traceId()));
            return new ConfirmLabelScanResult(updatedScan, savedFood);
        });
    }

    @Override
    public DietPlansView listMyDietPlans(UUID studentId) {
        boolean consentGranted = consentPort.hasActiveHealthDataSharingConsent(studentId);
        if (!featureSettings.dietPlansEnabled() || !consentGranted) {
            return new DietPlansView(featureSettings.dietPlansEnabled(), consentGranted, List.of());
        }
        return new DietPlansView(true, true, dietPlanRepository.findPublishedByStudent(studentId));
    }

    @Override
    public DietPlan createDietPlanDraft(CreateDietPlanCommand command) {
        requireDietPlansEnabled();
        requireVerifiedNutritionist(command.actor());
        if (!consentPort.studentExists(command.studentId())) {
            throw new NutritionException(ErrorCode.RESOURCE_NOT_FOUND, "Aluno não encontrado.");
        }
        if (!consentPort.hasActiveHealthDataSharingConsent(command.studentId())) {
            throw new NutritionException(
                    ErrorCode.FORBIDDEN,
                    "Aluno não concedeu ou revogou consentimento ativo de compartilhamento de"
                            + " dados de saúde (HEALTH_DATA_SHARING).");
        }
        if (command.items() == null || command.items().isEmpty()) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Plano alimentar deve conter ao menos um item.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            int nextVersion = dietPlanRepository.nextVersionNumber(command.studentId());
            List<DietItem> domainItems =
                    command.items().stream()
                            .map(i ->
                                    new DietItem(
                                            UUID.randomUUID(),
                                            i.ordinal(),
                                            i.mealSlot(),
                                            i.foodName(),
                                            i.amount(),
                                            i.unit(),
                                            i.energyKcal(),
                                            i.proteinG(),
                                            i.carbsG(),
                                            i.fatG(),
                                            i.notes()))
                            .toList();
            DietPlan draft =
                    DietPlan.createDraft(
                            command.studentId(),
                            command.actor().actorId(),
                            command.professionalRegistry(),
                            command.title(),
                            command.notes(),
                            nextVersion,
                            command.validFrom(),
                            command.validTo(),
                            domainItems,
                            now);
            DietPlan saved = dietPlanRepository.insert(draft);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "NUTRITION_DIET_PLAN_DRAFT_CREATED",
                            "NUTRITION_DIET_PLAN",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "student=" + saved.studentId() + ",v=" + saved.versionNumber(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public DietPlan publishDietPlan(PublishDietPlanCommand command) {
        requireDietPlansEnabled();
        requireVerifiedNutritionist(command.actor());
        if (command.idempotencyKey() == null) {
            throw new NutritionException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para publicar plano alimentar.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            DietPlan plan =
                    dietPlanRepository
                            .findByIdForUpdate(command.dietPlanId())
                            .orElseThrow(() ->
                                    new NutritionException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Plano alimentar não encontrado."));
            if (!plan.nutritionistId().equals(command.actor().actorId())) {
                throw new NutritionException(
                        ErrorCode.FORBIDDEN,
                        "Somente o nutricionista responsável pelo rascunho pode publicá-lo.");
            }
            if (!consentPort.hasActiveHealthDataSharingConsent(plan.studentId())) {
                throw new NutritionException(
                        ErrorCode.FORBIDDEN,
                        "Consentimento HEALTH_DATA_SHARING do aluno não está ativo para"
                                + " publicação.");
            }
            boolean transitioned = plan.publish(command.idempotencyKey(), now);
            if (!transitioned) {
                return plan;
            }
            DietPlan updated = dietPlanRepository.update(plan);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actor().actorId(),
                            "NUTRITION_DIET_PLAN_PUBLISHED",
                            "NUTRITION_DIET_PLAN",
                            updated.id().toString(),
                            AuditOutcome.SUCCESS,
                            "student=" + updated.studentId() + ",v=" + updated.versionNumber(),
                            command.traceId()));
            return updated;
        });
    }

    private DietReferenceTotals resolveActiveDietReference(UUID studentId, LocalDate date) {
        if (!featureSettings.dietPlansEnabled()
                || !consentPort.hasActiveHealthDataSharingConsent(studentId)) {
            return null;
        }
        Optional<DietPlan> activeOpt =
                dietPlanRepository.findPublishedByStudent(studentId).stream()
                        .filter(p -> p.isActiveOn(date))
                        .findFirst();
        if (activeOpt.isEmpty()) {
            return null;
        }
        DietPlan plan = activeOpt.get();
        BigDecimal energy = null;
        BigDecimal protein = null;
        BigDecimal carbs = null;
        BigDecimal fat = null;
        boolean eMiss = false;
        boolean pMiss = false;
        boolean cMiss = false;
        boolean fMiss = false;
        for (DietItem item : plan.items()) {
            if (item.energyKcal() == null) {
                eMiss = true;
            } else {
                energy = addNullable(energy, item.energyKcal());
            }
            if (item.proteinG() == null) {
                pMiss = true;
            } else {
                protein = addNullable(protein, item.proteinG());
            }
            if (item.carbsG() == null) {
                cMiss = true;
            } else {
                carbs = addNullable(carbs, item.carbsG());
            }
            if (item.fatG() == null) {
                fMiss = true;
            } else {
                fat = addNullable(fat, item.fatG());
            }
        }
        List<String> missing = new ArrayList<>();
        if (eMiss) {
            missing.add("energyKcal");
        }
        if (pMiss) {
            missing.add("proteinG");
        }
        if (cMiss) {
            missing.add("carbsG");
        }
        if (fMiss) {
            missing.add("fatG");
        }
        return new DietReferenceTotals(
                plan.id(),
                plan.versionNumber(),
                plan.title(),
                scale2(energy),
                scale2(protein),
                scale2(carbs),
                scale2(fat),
                List.copyOf(missing));
    }

    private void requireDietPlansEnabled() {
        if (!featureSettings.dietPlansEnabled()) {
            throw new NutritionException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "Prescrição de planos alimentares desabilitada até aprovação do gate ADR-08.");
        }
    }

    private static void requireVerifiedNutritionist(Actor actor) {
        if (actor == null || actor.roles() == null || !actor.roles().contains("NUTRITIONIST")) {
            throw new NutritionException(
                    ErrorCode.FORBIDDEN,
                    "Prescrição de dieta restrita a nutricionista habilitado (papel"
                            + " NUTRITIONIST).");
        }
    }

    private String resolveTimezone(String requested, UUID studentId) {
        if (requested != null && !requested.isBlank()) {
            return requested.trim();
        }
        return consentPort
                .findAccountTimezone(studentId)
                .filter(tz -> !tz.isBlank())
                .orElse(DEFAULT_TIMEZONE);
    }

    private static BigDecimal addNullable(BigDecimal acc, BigDecimal val) {
        return acc == null ? val : acc.add(val);
    }

    private static BigDecimal scale2(BigDecimal val) {
        return val == null ? null : val.setScale(2, RoundingMode.HALF_UP);
    }

    private static int normalizeLimit(int requested) {
        if (requested < 1) {
            return 20;
        }
        return Math.min(requested, 100);
    }

    private static String encodeTsCursor(Instant ts, UUID id) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((ts.toString() + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedTsCursor decodeTsCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedTsCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new NutritionException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private static String encodeNameCursor(String name, UUID id) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((name + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedNameCursor decodeNameCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedNameCursor(parts[0], UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new NutritionException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record DecodedTsCursor(Instant ts, UUID id) {}

    private record DecodedNameCursor(String name, UUID id) {}
}
