package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import java.util.List;
import java.util.UUID;

public interface ConsentRepository {

    List<ConsentRecord> findByAccountId(UUID accountId);

    ConsentRecord save(ConsentRecord record);
}
