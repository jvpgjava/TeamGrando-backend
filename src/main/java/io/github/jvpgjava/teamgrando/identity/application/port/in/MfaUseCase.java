package io.github.jvpgjava.teamgrando.identity.application.port.in;

import java.util.List;
import java.util.UUID;

public interface MfaUseCase {

    MfaEnrollmentResult enroll(UUID actorId, String traceId);

    MfaVerificationResult verify(VerifyMfaCommand command);

    record VerifyMfaCommand(UUID actorId, String otpCode, String traceId) {}

    record MfaEnrollmentResult(String secret, String otpauthUri) {}

    record MfaVerificationResult(boolean enabled, List<String> recoveryCodes) {}
}
