package io.github.jvpgjava.teamgrando.common.event;

@FunctionalInterface
public interface DomainEventHandler {

    void handle(DomainEventEnvelope event);
}
