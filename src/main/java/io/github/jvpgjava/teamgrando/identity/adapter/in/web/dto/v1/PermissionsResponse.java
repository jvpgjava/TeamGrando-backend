package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.util.Set;
import java.util.UUID;

public record PermissionsResponse(
        UUID accountId,
        Set<String> roles,
        Set<String> capabilities,
        boolean healthDataEnabled,
        boolean pilotAdultOnly) {}
