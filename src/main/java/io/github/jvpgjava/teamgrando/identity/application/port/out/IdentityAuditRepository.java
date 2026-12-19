package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;

public interface IdentityAuditRepository {

    void record(IdentityAuditEntry entry);
}
