package io.github.jvpgjava.teamgrando.common.event;

public interface OutboxPublisherPort {

    void publish(DomainEventEnvelope event);
}
