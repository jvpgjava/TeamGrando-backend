package io.github.jvpgjava.teamgrando.media.domain.model;

import java.util.Set;

public enum AssetKind {
    IMAGE_AVATAR(Set.of("image/jpeg", "image/png", "image/webp")),
    IMAGE_EVIDENCE(Set.of("image/jpeg", "image/png", "image/webp")),
    DOCUMENT_PDF(Set.of("application/pdf")),
    VIDEO_CLIP(Set.of("video/mp4"));

    private final Set<String> allowedMimeTypes;

    AssetKind(Set<String> allowedMimeTypes) {
        this.allowedMimeTypes = allowedMimeTypes;
    }

    public boolean allowsMimeType(String mimeType) {
        return mimeType != null && allowedMimeTypes.contains(mimeType);
    }

    public boolean isImage() {
        return this == IMAGE_AVATAR || this == IMAGE_EVIDENCE;
    }
}
