package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.util.UUID;

public record AcceptInvitationResponse(UUID accountId, String email, String displayName) {}
