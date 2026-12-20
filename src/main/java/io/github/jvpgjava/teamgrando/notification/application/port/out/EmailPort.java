package io.github.jvpgjava.teamgrando.notification.application.port.out;

public interface EmailPort {

    void send(EmailMessage message);

    record EmailMessage(
            String recipientEmail,
            String templateKey,
            String subject,
            String body,
            String idempotencyKey,
            String traceId) {}
}
