package io.github.jvpgjava.teamgrando.media.application;

import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import java.time.Duration;

public record MediaPolicySettings(
        long maxImageBytes,
        long maxDocumentBytes,
        long maxVideoBytes,
        long userQuotaBytes,
        Duration retentionPeriod) {

    public long maxBytesFor(AssetKind kind) {
        return switch (kind) {
            case IMAGE_AVATAR, IMAGE_EVIDENCE -> maxImageBytes;
            case DOCUMENT_PDF -> maxDocumentBytes;
            case VIDEO_CLIP -> maxVideoBytes;
        };
    }
}
