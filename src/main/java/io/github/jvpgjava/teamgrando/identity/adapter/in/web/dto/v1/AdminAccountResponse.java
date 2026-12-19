package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.util.Set;
import java.util.UUID;

public record AdminAccountResponse(
        UUID id,
        String email,
        String displayName,
        String status,
        Set<String> roles,
        long version) {}
