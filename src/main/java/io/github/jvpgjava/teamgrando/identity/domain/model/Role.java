package io.github.jvpgjava.teamgrando.identity.domain.model;

public enum Role {
    OWNER,
    COACH,
    STUDENT,
    NUTRITIONIST,
    EDITOR,
    MODERATOR;

    public boolean requiresMfa() {
        return this == OWNER;
    }
}
