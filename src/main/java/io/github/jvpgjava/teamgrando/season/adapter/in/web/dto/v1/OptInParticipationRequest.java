package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record OptInParticipationRequest(@Size(max = 48) String displayHandle) {}
