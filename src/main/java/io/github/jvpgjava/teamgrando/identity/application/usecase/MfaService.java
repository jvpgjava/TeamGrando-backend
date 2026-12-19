package io.github.jvpgjava.teamgrando.identity.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.MfaUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactorStatus;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

public final class MfaService implements MfaUseCase {

    private final AccountRepository accountRepository;
    private final MfaRepository mfaRepository;
    private final IdentityAuditRepository auditRepository;
    private final TokenCryptoPort tokenCrypto;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final IdentityPolicySettings settings;

    public MfaService(
            AccountRepository accountRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        this.accountRepository = accountRepository;
        this.mfaRepository = mfaRepository;
        this.auditRepository = auditRepository;
        this.tokenCrypto = tokenCrypto;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.settings = settings;
    }

    @Override
    public MfaEnrollmentResult enroll(UUID actorId, String traceId) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            Account account =
                    accountRepository
                            .findById(actorId)
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.UNAUTHORIZED,
                                            "Conta autenticada não encontrada."));

            MfaFactor existing = mfaRepository.findFactorByAccountId(actorId).orElse(null);
            if (existing != null && existing.isActive()) {
                throw new IdentityException(
                        ErrorCode.CONFLICT, "MFA já está ativo para esta conta.");
            }

            String secretBase32 = tokenCrypto.generateTotpSecretBase32();
            String encryptedSecret = tokenCrypto.encryptSecret(secretBase32);

            MfaFactor factor;
            if (existing != null) {
                existing.resetPendingSecret(encryptedSecret);
                factor = existing;
            } else {
                factor =
                        new MfaFactor(
                                UUID.randomUUID(),
                                actorId,
                                encryptedSecret,
                                MfaFactorStatus.PENDING,
                                now,
                                null,
                                null);
            }
            mfaRepository.saveFactor(factor);

            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            actorId,
                            "MFA_ENROLL_STARTED",
                            "MFA_FACTOR",
                            factor.id().toString(),
                            AuditOutcome.SUCCESS,
                            "pending_verification",
                            traceId,
                            now));

            String issuer = URLEncoder.encode(settings.mfaIssuer(), StandardCharsets.UTF_8);
            String label =
                    URLEncoder.encode(
                            settings.mfaIssuer() + ":" + account.email().value(),
                            StandardCharsets.UTF_8);
            String uri =
                    "otpauth://totp/"
                            + label
                            + "?secret="
                            + secretBase32
                            + "&issuer="
                            + issuer
                            + "&digits=6&period="
                            + TotpGenerator.TIME_STEP_SECONDS;
            return new MfaEnrollmentResult(secretBase32, uri);
        });
    }

    @Override
    public MfaVerificationResult verify(VerifyMfaCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            MfaFactor factor =
                    mfaRepository
                            .findFactorByAccountId(command.actorId())
                            .orElseThrow(() ->
                                    new IdentityException(
                                            ErrorCode.UNPROCESSABLE_ENTITY,
                                            "Inicie o cadastro de MFA antes de verificar o"
                                                    + " código."));

            String plainSecret = tokenCrypto.decryptSecret(factor.secretEncrypted());
            OptionalLong matchedStep =
                    TotpGenerator.verifyCode(plainSecret, command.otpCode(), now, 1);
            if (matchedStep.isEmpty()) {
                auditRepository.record(
                        new IdentityAuditEntry(
                                UUID.randomUUID(),
                                command.actorId(),
                                "MFA_VERIFY",
                                "MFA_FACTOR",
                                factor.id().toString(),
                                AuditOutcome.FAILURE,
                                "invalid_otp",
                                command.traceId(),
                                now));
                throw new IdentityException(ErrorCode.UNPROCESSABLE_ENTITY, "Código MFA inválido.");
            }

            factor.activate(now, matchedStep.getAsLong());
            mfaRepository.saveFactor(factor);

            List<String> rawRecoveryCodes = new ArrayList<>();
            List<String> hashedRecoveryCodes = new ArrayList<>();
            for (int i = 0; i < settings.recoveryCodeCount(); i++) {
                String rawCode = tokenCrypto.generateRecoveryCode();
                rawRecoveryCodes.add(rawCode);
                hashedRecoveryCodes.add(tokenCrypto.sha256Hex(rawCode));
            }
            mfaRepository.replaceRecoveryCodeHashes(command.actorId(), hashedRecoveryCodes, now);

            auditRepository.record(
                    new IdentityAuditEntry(
                            UUID.randomUUID(),
                            command.actorId(),
                            "MFA_ENABLED",
                            "MFA_FACTOR",
                            factor.id().toString(),
                            AuditOutcome.SUCCESS,
                            "verified",
                            command.traceId(),
                            now));

            return new MfaVerificationResult(true, List.copyOf(rawRecoveryCodes));
        });
    }
}
