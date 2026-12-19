package io.github.jvpgjava.teamgrando.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactorStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.PasswordResetToken;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
import io.github.jvpgjava.teamgrando.identity.domain.service.PasswordPolicy;
import io.github.jvpgjava.teamgrando.identity.domain.service.TotpGenerator;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityDomainTest {

    private static final Instant T0 = Instant.parse("2026-12-19T20:00:00Z");

    @Test
    void emailAddressNormalizesAndRejectsInvalidInputs() {
        EmailAddress email = new EmailAddress("  Alice.Silva@Example.COM  ");
        assertThat(email.value()).isEqualTo("alice.silva@example.com");
        assertThat(email.localPart()).isEqualTo("alice.silva");

        assertThatThrownBy(() -> new EmailAddress(null))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> new EmailAddress("   ")).isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> new EmailAddress("not-an-email"))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> new EmailAddress("a".repeat(250) + "@example.com"))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void passwordPolicyEnforcesLengthBlocklistAndEmailRule() {
        EmailAddress email = new EmailAddress("aluno.forte@teamgrando.io");

        PasswordPolicy.validate("FraseSeguraParaTreino!2026", email);
        PasswordPolicy.validate("FraseSeguraParaTreino!2026", null);

        assertThatThrownBy(() -> PasswordPolicy.validate(null, email))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() -> PasswordPolicy.validate("   ", email))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("curta123", email))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("x".repeat(129), email))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("Password1234", email))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("MinhaAluno.Forte2026!", email))
                .isInstanceOf(IdentityException.class);
        // Short email local part (<4 chars) is allowed even if substring matches.
        PasswordPolicy.validate("superstrongpassphrase99", new EmailAddress("ana@teamgrando.io"));
    }

    @Test
    void totpGeneratorMatchesRfc6238TestVectorAndRejectsInvalidCodes() {
        // RFC 6238 SHA-1 test seed "12345678901234567890" at T = 59s -> 287082
        String rfcSeedBase32 =
                TotpGenerator.encodeBase32(
                        "12345678901234567890".getBytes(StandardCharsets.US_ASCII));
        assertThat(TotpGenerator.generateCode(rfcSeedBase32, Instant.ofEpochSecond(59)))
                .isEqualTo("287082");

        // Base32 encode/decode round-trip including non-multiple-of-5 lengths
        byte[] sample = new byte[] {1, 2, 3, 4, 5, 6, 7};
        assertThat(TotpGenerator.decodeBase32(TotpGenerator.encodeBase32(sample)))
                .containsExactly(sample);

        String code = TotpGenerator.generateCode(rfcSeedBase32, T0);
        assertThat(TotpGenerator.verifyCode(rfcSeedBase32, code, T0.plusSeconds(25), 1))
                .isPresent();
        assertThat(TotpGenerator.verifyCode(rfcSeedBase32, "000000", T0, 0)).isEmpty();
        assertThat(TotpGenerator.verifyCode(rfcSeedBase32, "abc", T0, 1)).isEmpty();
        assertThat(TotpGenerator.verifyCode(rfcSeedBase32, null, T0, 1)).isEmpty();
        assertThatThrownBy(() -> TotpGenerator.decodeBase32("INVALID!BASE32"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void accountLifecycleEnforcesInvariants() {
        EmailAddress email = new EmailAddress("student@teamgrando.io");
        Account student = Account.createPendingStudent(UUID.randomUUID(), email, "João Grando", T0);

        assertThat(student.status()).isEqualTo(AccountStatus.PENDING_ACTIVATION);
        assertThat(student.isActive()).isFalse();
        assertThat(student.hasRole(Role.STUDENT)).isTrue();
        assertThat(student.isOwner()).isFalse();
        assertThat(Role.OWNER.requiresMfa()).isTrue();
        assertThat(Role.STUDENT.requiresMfa()).isFalse();

        // Cannot reactivate before password is set
        assertThatThrownBy(() -> student.reactivate(T0))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Adult-only gate rejects activation without age18Confirmed
        assertThatThrownBy(() -> student.activate("hash", false, true, T0))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        student.activate("hash-argon2", true, true, T0.plusSeconds(10));
        assertThat(student.isActive()).isTrue();
        assertThat(student.ageVerified()).isTrue();

        // Double activation rejected
        assertThatThrownBy(() -> student.activate("hash2", true, true, T0.plusSeconds(20)))
                .isInstanceOf(IdentityException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Profile updates & validation
        student.updateProfile("João Atualizado", "en-US", "UTC", T0.plusSeconds(30));
        assertThat(student.displayName()).isEqualTo("João Atualizado");
        assertThat(student.locale()).isEqualTo("en-US");
        assertThat(student.timezone()).isEqualTo("UTC");
        student.updateProfile(null, null, null, T0.plusSeconds(35));

        assertThatThrownBy(() -> student.updateProfile(" ", null, null, T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> student.updateProfile("x".repeat(121), null, null, T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> student.updateProfile(null, "invalid_loc", null, T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> student.updateProfile(null, null, "Mars/Olympus", T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> student.updateProfile(null, null, " ", T0))
                .isInstanceOf(IdentityException.class);

        // Suspend & reactivate & password change
        student.suspend(T0.plusSeconds(40));
        assertThat(student.isSuspended()).isTrue();
        student.reactivate(T0.plusSeconds(50));
        assertThat(student.isActive()).isTrue();
        student.changePassword("hash-new", T0.plusSeconds(60));
        assertThat(student.passwordHash()).isEqualTo("hash-new");

        // Roles replacement & MFA flag upgrade when OWNER granted
        assertThatThrownBy(() -> student.replaceRoles(Set.of(), T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() -> student.replaceRoles(null, T0))
                .isInstanceOf(IdentityException.class);
        student.replaceRoles(Set.of(Role.OWNER, Role.COACH), T0.plusSeconds(70));
        assertThat(student.isOwner()).isTrue();
        assertThat(student.mfaRequired()).isTrue();

        // Empty roles rejected on factory
        assertThatThrownBy(() ->
                        Account.createActiveWithRoles(
                                UUID.randomUUID(), email, "Name", "hash", Set.of(), true, T0))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void coachAssignmentInvitationResetSessionAndMfaFactorInvariantsWork() {
        UUID coachId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        assertThatThrownBy(() ->
                        new CoachAssignment(
                                UUID.randomUUID(), coachId, coachId, T0, null, null, ownerId, T0))
                .isInstanceOf(IdentityException.class);
        assertThatThrownBy(() ->
                        new CoachAssignment(
                                UUID.randomUUID(), coachId, studentId, T0, T0, null, ownerId, T0))
                .isInstanceOf(IdentityException.class);

        CoachAssignment assignment =
                new CoachAssignment(
                        UUID.randomUUID(),
                        coachId,
                        studentId,
                        T0,
                        T0.plusSeconds(3600),
                        null,
                        ownerId,
                        T0);
        assertThat(assignment.isActiveAt(T0.minusSeconds(1))).isFalse();
        assertThat(assignment.isActiveAt(T0.plusSeconds(10))).isTrue();
        assertThat(assignment.isActiveAt(T0.plusSeconds(3600))).isFalse();
        assignment.revoke(T0.plusSeconds(20));
        assignment.revoke(T0.plusSeconds(30));
        assertThat(assignment.isActiveAt(T0.plusSeconds(25))).isFalse();

        // Invitation
        Invitation inv =
                new Invitation(
                        UUID.randomUUID(),
                        studentId,
                        "hash",
                        ownerId,
                        T0.plusSeconds(60),
                        null,
                        null,
                        T0);
        assertThat(inv.isUsableAt(T0.plusSeconds(10))).isTrue();
        assertThat(inv.isUsableAt(T0.plusSeconds(61))).isFalse();
        inv.consume(T0.plusSeconds(10));
        assertThatThrownBy(() -> inv.consume(T0.plusSeconds(11)))
                .isInstanceOf(IdentityException.class);
        inv.revoke(T0.plusSeconds(12));
        assertThat(inv.revokedAt()).isNull();

        Invitation revocable =
                new Invitation(
                        UUID.randomUUID(),
                        studentId,
                        "hash2",
                        ownerId,
                        T0.plusSeconds(60),
                        null,
                        null,
                        T0);
        revocable.revoke(T0.plusSeconds(5));
        assertThat(revocable.isUsableAt(T0.plusSeconds(6))).isFalse();

        // PasswordResetToken
        PasswordResetToken resetToken =
                new PasswordResetToken(
                        UUID.randomUUID(), studentId, "rhash", T0.plusSeconds(60), null, T0);
        assertThat(resetToken.isUsableAt(T0.plusSeconds(10))).isTrue();
        assertThat(resetToken.isUsableAt(T0.plusSeconds(61))).isFalse();
        resetToken.consume(T0.plusSeconds(10));
        assertThatThrownBy(() -> resetToken.consume(T0.plusSeconds(11)))
                .isInstanceOf(IdentityException.class);

        // AuthSession
        AuthSession session =
                new AuthSession(
                        UUID.randomUUID(),
                        studentId,
                        UUID.randomUUID(),
                        "shash",
                        SessionTransport.WEB_COOKIE,
                        " ",
                        "ua",
                        "127.0.0.xxx",
                        T0,
                        T0,
                        T0.plusSeconds(60),
                        T0.plusSeconds(120),
                        null,
                        null,
                        null);
        assertThat(session.deviceLabel()).isEqualTo("unknown");
        assertThat(session.isActiveAt(T0.plusSeconds(10))).isTrue();
        assertThat(session.isActiveAt(T0.plusSeconds(61))).isFalse();
        session.markRotated(T0.plusSeconds(20));
        assertThat(session.isRotated()).isTrue();
        assertThat(session.isActiveAt(T0.plusSeconds(25))).isFalse();
        session.revoke(T0.plusSeconds(30), "TEST");
        session.revoke(T0.plusSeconds(35), "SECOND");
        assertThat(session.isRevoked()).isTrue();
        assertThat(session.revocationReason()).isEqualTo("TEST");

        // MfaFactor
        MfaFactor factor =
                new MfaFactor(
                        UUID.randomUUID(), ownerId, "enc", MfaFactorStatus.PENDING, T0, null, null);
        assertThat(factor.isActive()).isFalse();
        factor.resetPendingSecret("enc2");
        factor.activate(T0.plusSeconds(10), 100L);
        assertThat(factor.isActive()).isTrue();
        assertThatThrownBy(() -> factor.recordOtpStepUsed(100L))
                .isInstanceOf(IdentityException.class);
        factor.recordOtpStepUsed(101L);
        assertThat(factor.lastUsedStep()).isEqualTo(101L);
    }
}
