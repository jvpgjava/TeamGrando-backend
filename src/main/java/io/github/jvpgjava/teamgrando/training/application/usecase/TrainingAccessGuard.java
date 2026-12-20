package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.util.Set;
import java.util.UUID;

final class TrainingAccessGuard {

    private TrainingAccessGuard() {}

    static boolean isOwner(Set<String> roles) {
        return roles != null && roles.contains("OWNER");
    }

    static boolean isCoach(Set<String> roles) {
        return roles != null && roles.contains("COACH");
    }

    static void requireCoachOrOwner(Set<String> roles, boolean mfaEnrollmentRequired) {
        if (!isOwner(roles) && !isCoach(roles)) {
            throw new TrainingException(
                    ErrorCode.FORBIDDEN,
                    "Operação permitida apenas para treinadores ou proprietários autorizados.");
        }
        if (isOwner(roles) && mfaEnrollmentRequired) {
            throw new TrainingException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para esta operação.");
        }
    }

    static void requirePlanAccess(
            UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired, UUID planCoachId) {
        requireCoachOrOwner(roles, mfaEnrollmentRequired);
        if (!isOwner(roles) && !actorId.equals(planCoachId)) {
            throw new TrainingException(
                    ErrorCode.FORBIDDEN,
                    "Você não possui permissão para acessar ou editar este plano de treino.");
        }
    }
}
