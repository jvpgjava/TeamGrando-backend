package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.Account;
import java.time.Instant;
import java.util.UUID;

public interface AccessTokenPort {

    IssuedAccessToken issue(Account account, UUID sessionId, Instant now);

    record IssuedAccessToken(String token, Instant expiresAt, String jti) {}
}
