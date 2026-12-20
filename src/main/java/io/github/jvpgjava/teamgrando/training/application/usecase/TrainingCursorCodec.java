package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

final class TrainingCursorCodec {

    private TrainingCursorCodec() {}

    static String encode(Instant createdAt, UUID id) {
        String raw = createdAt.toString() + "|" + id;
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static DecodedCursor decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor format");
            }
            return new DecodedCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    static int normalizeLimit(int requestedLimit) {
        if (requestedLimit < 1) {
            return 20;
        }
        return Math.min(requestedLimit, 100);
    }

    record DecodedCursor(Instant createdAt, UUID id) {}
}
