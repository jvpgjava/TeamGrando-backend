package io.github.jvpgjava.teamgrando.common.error;

public enum ErrorCode {
    VALIDATION_ERROR("validation-error"),
    MALFORMED_REQUEST("malformed-request"),
    UNAUTHORIZED("unauthorized"),
    INVALID_CREDENTIALS("invalid-credentials"),
    MFA_REQUIRED("mfa-required"),
    INVALID_TOKEN("invalid-token"),
    FORBIDDEN("forbidden"),
    ACCOUNT_SUSPENDED("account-suspended"),
    RESOURCE_NOT_FOUND("resource-not-found"),
    METHOD_NOT_ALLOWED("method-not-allowed"),
    PAYLOAD_TOO_LARGE("payload-too-large"),
    UNSUPPORTED_MEDIA_TYPE("unsupported-media-type"),
    REQUESTED_RANGE_NOT_SATISFIABLE("requested-range-not-satisfiable"),
    SERVICE_UNAVAILABLE("service-unavailable"),
    CONFLICT("conflict"),
    IDEMPOTENCY_CONFLICT("idempotency-conflict"),
    LAST_OWNER_PROTECTED("last-owner-protected"),
    PRECONDITION_REQUIRED("precondition-required"),
    STALE_VERSION("stale-version"),
    UNPROCESSABLE_ENTITY("unprocessable-entity"),
    RATE_LIMITED("rate-limited"),
    INTERNAL_ERROR("internal-error");

    private final String slug;

    ErrorCode(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }
}
