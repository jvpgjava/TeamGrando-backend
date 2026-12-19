package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.util.Set;

public record UpdateAdminAccountRequest(AccountStatus status, Set<Role> roles) {}
