package io.github.jvpgjava.teamgrando.identity.application.port.in;

public interface OwnerBootstrapUseCase {

    boolean bootstrapOwner(BootstrapOwnerCommand command);

    record BootstrapOwnerCommand(String email, String displayName, String rawPassword) {}
}
