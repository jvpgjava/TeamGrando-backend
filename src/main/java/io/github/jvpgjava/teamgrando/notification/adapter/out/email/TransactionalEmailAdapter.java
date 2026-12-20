package io.github.jvpgjava.teamgrando.notification.adapter.out.email;

import io.github.jvpgjava.teamgrando.notification.application.port.out.EmailPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TransactionalEmailAdapter implements EmailPort {

    private static final Logger log = LoggerFactory.getLogger(TransactionalEmailAdapter.class);

    @Override
    public void send(EmailMessage message) {
        // Structured observability without PII, email address, or sensitive plaintext body/tokens.
        log.info(
                "Transactional email dispatched template={} idempotencyKey={} traceId={}",
                message.templateKey(),
                message.idempotencyKey(),
                message.traceId());
    }
}
