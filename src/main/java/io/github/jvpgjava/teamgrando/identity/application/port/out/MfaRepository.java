package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MfaRepository {

    Optional<MfaFactor> findFactorByAccountId(UUID accountId);

    MfaFactor saveFactor(MfaFactor factor);

    void replaceRecoveryCodeHashes(UUID accountId, List<String> codeHashes, Instant now);

    boolean consumeRecoveryCodeHash(UUID accountId, String codeHash, Instant now);
}
