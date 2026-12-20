package io.github.jvpgjava.teamgrando.bootstrap.config;

import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthCookieSettings;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.AesGcmTokenCryptoAdapter;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.RsaJwtAccessTokenAdapter;
import io.github.jvpgjava.teamgrando.identity.application.IdentityPolicySettings;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AdminIdentityUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthenticatedActorQuery;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ConsentAndPrivacyUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.MfaUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.OwnerBootstrapUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.in.ProfileAndSessionsUseCase;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccessTokenPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AccountRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthThrottlePort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityNotificationPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.InvitationRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordHasherPort;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordResetTokenRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.PrivacyRequestRepository;
import io.github.jvpgjava.teamgrando.identity.application.port.out.TokenCryptoPort;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AdminIdentityService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AuthService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.AuthenticatedActorService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.ConsentAndPrivacyService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.MfaService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.OwnerBootstrapService;
import io.github.jvpgjava.teamgrando.identity.application.usecase.ProfileAndSessionsService;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@EnableConfigurationProperties(IdentitySecurityProperties.class)
public class IdentityWiringConfig {

    private static final Logger log = LoggerFactory.getLogger(IdentityWiringConfig.class);

    @Bean
    public TransactionPort transactionPort(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        return new TransactionPort() {
            @Override
            public <T> T executeInTransaction(Supplier<T> action) {
                return template.execute(status -> action.get());
            }
        };
    }

    @Bean
    public IdentityPolicySettings identityPolicySettings(IdentitySecurityProperties props) {
        return new IdentityPolicySettings(
                props.jwt().accessTokenTtl(),
                props.jwt().refreshInactivityTtl(),
                props.jwt().refreshAbsoluteTtl(),
                props.invitationTtl(),
                props.passwordResetTtl(),
                props.throttle().loginMaxAttempts(),
                props.throttle().loginWindow(),
                props.throttle().resetMaxAttempts(),
                props.throttle().resetWindow(),
                props.mfa().recoveryCodeCount(),
                props.mfa().issuer(),
                props.policy().pilotAdultOnly(),
                props.policy().healthDataEnabled(),
                props.policy().termsPolicyVersion(),
                props.policy().privacyPolicyVersion());
    }

    @Bean
    public AuthCookieSettings authCookieSettings(IdentitySecurityProperties props) {
        return new AuthCookieSettings(
                props.cookie().refreshName(),
                props.cookie().csrfName(),
                props.cookie().csrfHeaderName(),
                props.cookie().path(),
                props.cookie().secure(),
                props.cookie().sameSite(),
                props.cookie().allowedOrigins());
    }

    @Bean
    public TokenCryptoPort tokenCryptoPort(IdentitySecurityProperties props) {
        return new AesGcmTokenCryptoAdapter(
                props.mfa().encryptionKeyBase64(), props.mfa().allowEphemeralDevKey());
    }

    @Bean
    public RsaJwtAccessTokenAdapter rsaJwtAccessTokenAdapter(
            IdentitySecurityProperties props, TimeProvider timeProvider) {
        return new RsaJwtAccessTokenAdapter(
                props.jwt().keyId(),
                props.jwt().privateKeyPath(),
                props.jwt().publicKeyPath(),
                props.jwt().issuer(),
                props.jwt().audience(),
                props.jwt().accessTokenTtl(),
                props.jwt().allowEphemeralDevKeys(),
                timeProvider);
    }

    @Bean
    public AuthUseCase authUseCase(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            InvitationRepository invitationRepository,
            PasswordResetTokenRepository resetTokenRepository,
            MfaRepository mfaRepository,
            ConsentRepository consentRepository,
            IdentityAuditRepository auditRepository,
            PasswordHasherPort passwordHasher,
            TokenCryptoPort tokenCrypto,
            AccessTokenPort accessTokenPort,
            AuthThrottlePort throttlePort,
            IdentityNotificationPort notificationPort,
            OutboxPublisherPort outboxPublisher,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        return new AuthService(
                accountRepository,
                sessionRepository,
                invitationRepository,
                resetTokenRepository,
                mfaRepository,
                consentRepository,
                auditRepository,
                passwordHasher,
                tokenCrypto,
                accessTokenPort,
                throttlePort,
                notificationPort,
                outboxPublisher,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public MfaUseCase mfaUseCase(
            AccountRepository accountRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        return new MfaService(
                accountRepository,
                mfaRepository,
                auditRepository,
                tokenCrypto,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public ProfileAndSessionsUseCase profileAndSessionsUseCase(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        return new ProfileAndSessionsService(
                accountRepository,
                sessionRepository,
                mfaRepository,
                auditRepository,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public AdminIdentityUseCase adminIdentityUseCase(
            AccountRepository accountRepository,
            CoachAssignmentRepository coachAssignmentRepository,
            InvitationRepository invitationRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            IdentityNotificationPort notificationPort,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        return new AdminIdentityService(
                accountRepository,
                coachAssignmentRepository,
                invitationRepository,
                sessionRepository,
                mfaRepository,
                auditRepository,
                tokenCrypto,
                notificationPort,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public ConsentAndPrivacyUseCase consentAndPrivacyUseCase(
            AccountRepository accountRepository,
            ConsentRepository consentRepository,
            PrivacyRequestRepository privacyRequestRepository,
            IdentityAuditRepository auditRepository,
            TokenCryptoPort tokenCrypto,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            IdentityPolicySettings settings) {
        return new ConsentAndPrivacyService(
                accountRepository,
                consentRepository,
                privacyRequestRepository,
                auditRepository,
                tokenCrypto,
                transactionPort,
                timeProvider,
                settings);
    }

    @Bean
    public OwnerBootstrapUseCase ownerBootstrapUseCase(
            AccountRepository accountRepository,
            IdentityAuditRepository auditRepository,
            PasswordHasherPort passwordHasher,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        return new OwnerBootstrapService(
                accountRepository, auditRepository, passwordHasher, transactionPort, timeProvider);
    }

    @Bean
    public AuthenticatedActorQuery authenticatedActorQuery(
            AccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            MfaRepository mfaRepository,
            TimeProvider timeProvider) {
        return new AuthenticatedActorService(
                accountRepository, sessionRepository, mfaRepository, timeProvider);
    }

    @Bean
    public ApplicationRunner ownerBootstrapRunner(
            IdentitySecurityProperties props, OwnerBootstrapUseCase ownerBootstrapUseCase) {
        return args -> {
            if (props.bootstrapOwner() == null || !props.bootstrapOwner().enabled()) {
                return;
            }
            boolean created =
                    ownerBootstrapUseCase.bootstrapOwner(
                            new OwnerBootstrapUseCase.BootstrapOwnerCommand(
                                    props.bootstrapOwner().email(),
                                    props.bootstrapOwner().displayName(),
                                    props.bootstrapOwner().password()));
            if (created) {
                log.info(
                        "Initial OWNER account bootstrapped successfully. Disable"
                                + " BOOTSTRAP_OWNER_ENABLED after completing MFA enrollment.");
            }
        };
    }
}
