package io.github.jvpgjava.teamgrando.common.error;

public enum ErrorCode {
    VALIDATION_ERROR("validation-error"),
    MALFORMED_REQUEST("malformed-request"),
    UNAUTHORIZED("unauthorized"),
    FORBIDDEN("forbidden"),
    RESOURCE_NOT_FOUND("resource-not-found"),
    METHOD_NOT_ALLOWED("method-not-allowed"),
    UNSUPPORTED_MEDIA_TYPE("unsupported-media-type"),
    CONFLICT("conflict"),
    INTERNAL_ERROR("internal-error");

    private final String slug;

    ErrorCode(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }
}
