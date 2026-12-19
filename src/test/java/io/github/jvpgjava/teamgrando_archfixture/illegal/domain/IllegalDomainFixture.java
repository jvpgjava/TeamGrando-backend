package io.github.jvpgjava.teamgrando_archfixture.illegal.domain;

import org.springframework.stereotype.Component;

@Component
public final class IllegalDomainFixture {

    public String forbiddenFrameworkDependency() {
        return "illegal";
    }
}
