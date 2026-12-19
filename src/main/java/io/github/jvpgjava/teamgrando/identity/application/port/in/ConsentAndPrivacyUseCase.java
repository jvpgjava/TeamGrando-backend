package io.github.jvpgjava.teamgrando.identity.application.port.in;

import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ConsentAndPrivacyUseCase {

    List<ConsentRecord> listMyConsents(UUID actorId);

    ConsentRecord recordConsent(RecordConsentCommand command);

    PrivacyRequestResult submitPrivacyRequest(SubmitPrivacyRequestCommand command);

    PrivacyRequestResult getMyPrivacyRequest(UUID actorId, UUID requestId);

    record RecordConsentCommand(
            UUID actorId,
            String policyVersion,
            ConsentPurpose purpose,
            ConsentChoice choice,
            String traceId) {}

    record SubmitPrivacyRequestCommand(
            UUID actorId,
            PrivacyRequestType requestType,
            String reason,
            UUID idempotencyKey,
            String traceId) {}

    record PrivacyRequestResult(
            UUID id,
            PrivacyRequestType requestType,
            PrivacyRequestStatus status,
            String reason,
            Instant requestedAt,
            Instant updatedAt,
            boolean replayed) {}
}
