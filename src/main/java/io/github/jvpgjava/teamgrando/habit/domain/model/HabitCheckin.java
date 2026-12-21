package io.github.jvpgjava.teamgrando.habit.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public final class HabitCheckin {

    private final UUID id;
    private final UUID goalId;
    private final UUID studentId;
    private final LocalDate localDate;
    private final String periodKey;
    private final UUID assetId;
    private final String assetSha256;
    private final boolean duplicateHashSignal;
    private final boolean usedAccessibleAlternative;
    private final String note;
    private CheckinStatus status;
    private final UUID idempotencyKey;
    private final Instant submittedAt;
    private Instant reviewedAt;
    private Instant updatedAt;
    private long version;

    public HabitCheckin(
            UUID id,
            UUID goalId,
            UUID studentId,
            LocalDate localDate,
            String periodKey,
            UUID assetId,
            String assetSha256,
            boolean duplicateHashSignal,
            boolean usedAccessibleAlternative,
            String note,
            CheckinStatus status,
            UUID idempotencyKey,
            Instant submittedAt,
            Instant reviewedAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.goalId = Objects.requireNonNull(goalId, "goalId is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.localDate = Objects.requireNonNull(localDate, "localDate is required");
        this.periodKey = Objects.requireNonNull(periodKey, "periodKey is required");
        this.assetId = assetId;
        this.assetSha256 = assetSha256;
        this.duplicateHashSignal = duplicateHashSignal;
        this.usedAccessibleAlternative = usedAccessibleAlternative;
        this.note = normalizeOptional(note, 500);
        this.status = Objects.requireNonNull(status, "status is required");
        this.idempotencyKey = idempotencyKey;
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt is required");
        this.reviewedAt = reviewedAt;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static HabitCheckin submit(
            HabitGoal goal,
            LocalDate localDate,
            UUID assetId,
            String assetSha256,
            boolean duplicateHashSignal,
            boolean usedAccessibleAlternative,
            String note,
            boolean autoApprove,
            UUID idempotencyKey,
            Instant now) {
        if (goal.proofPolicy() == ProofPolicy.REQUIRED_WITH_ALTERNATIVE
                && assetId == null
                && !usedAccessibleAlternative) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Este hábito requer anexo de evidência READY ou uso explícito da alternativa"
                            + " acessível com observação.");
        }
        if (usedAccessibleAlternative && (note == null || note.isBlank())) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Ao utilizar a alternativa acessível, informe uma breve observação textual.");
        }
        CheckinStatus initialStatus =
                autoApprove && assetId == null ? CheckinStatus.APPROVED : CheckinStatus.SUBMITTED;
        return new HabitCheckin(
                UUID.randomUUID(),
                goal.id(),
                goal.studentId(),
                localDate,
                goal.frequency().periodKey(localDate),
                assetId,
                assetSha256,
                duplicateHashSignal,
                usedAccessibleAlternative,
                note,
                initialStatus,
                idempotencyKey,
                now,
                initialStatus == CheckinStatus.APPROVED ? now : null,
                now,
                0L);
    }

    public void applyReviewDecision(ReviewDecision decision, Instant now) {
        switch (decision) {
            case APPROVE -> {
                if (this.status != CheckinStatus.SUBMITTED) {
                    throw new HabitException(
                            ErrorCode.CONFLICT,
                            "Somente check-ins submetidos (SUBMITTED) podem ser aprovados.");
                }
                this.status = CheckinStatus.APPROVED;
            }
            case REJECT -> {
                if (this.status != CheckinStatus.SUBMITTED) {
                    throw new HabitException(
                            ErrorCode.CONFLICT,
                            "Somente check-ins submetidos (SUBMITTED) podem ser rejeitados.");
                }
                this.status = CheckinStatus.REJECTED;
            }
            case REVOKE -> {
                if (this.status != CheckinStatus.APPROVED) {
                    throw new HabitException(
                            ErrorCode.CONFLICT,
                            "Somente check-ins aprovados (APPROVED) podem ser revogados.");
                }
                this.status = CheckinStatus.REVOKED;
            }
        }
        this.reviewedAt = Objects.requireNonNull(now, "now is required");
        this.updatedAt = now;
    }

    public void upholdAppeal(Instant now) {
        if (this.status != CheckinStatus.REJECTED && this.status != CheckinStatus.REVOKED) {
            throw new HabitException(
                    ErrorCode.CONFLICT,
                    "Somente check-ins rejeitados ou revogados podem ser restaurados por recurso.");
        }
        this.status = CheckinStatus.APPROVED;
        this.reviewedAt = Objects.requireNonNull(now, "now is required");
        this.updatedAt = now;
    }

    private static String normalizeOptional(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > max) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Observação excede o limite de " + max + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID goalId() {
        return goalId;
    }

    public UUID studentId() {
        return studentId;
    }

    public LocalDate localDate() {
        return localDate;
    }

    public String periodKey() {
        return periodKey;
    }

    public UUID assetId() {
        return assetId;
    }

    public String assetSha256() {
        return assetSha256;
    }

    public boolean duplicateHashSignal() {
        return duplicateHashSignal;
    }

    public boolean usedAccessibleAlternative() {
        return usedAccessibleAlternative;
    }

    public String note() {
        return note;
    }

    public CheckinStatus status() {
        return status;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public Instant submittedAt() {
        return submittedAt;
    }

    public Instant reviewedAt() {
        return reviewedAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
