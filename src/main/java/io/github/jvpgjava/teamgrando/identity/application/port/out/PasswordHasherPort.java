package io.github.jvpgjava.teamgrando.identity.application.port.out;

public interface PasswordHasherPort {

    String hash(String rawPassword);

    boolean matches(String rawPassword, String encodedHash);
}
