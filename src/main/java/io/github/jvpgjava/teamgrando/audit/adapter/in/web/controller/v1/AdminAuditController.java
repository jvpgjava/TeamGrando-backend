package io.github.jvpgjava.teamgrando.audit.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.audit.adapter.in.web.apidocs.v1.AdminAuditApiDocs;
import io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1.AuditPageResponse;
import io.github.jvpgjava.teamgrando.audit.adapter.in.web.mapper.v1.AuditHttpMapper;
import io.github.jvpgjava.teamgrando.audit.application.port.in.QueryAuditUseCase;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/audit")
public final class AdminAuditController implements AdminAuditApiDocs {

    private final QueryAuditUseCase queryAuditUseCase;
    private final AuditHttpMapper mapper;

    public AdminAuditController(QueryAuditUseCase queryAuditUseCase, AuditHttpMapper mapper) {
        this.queryAuditUseCase = queryAuditUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping
    public ResponseEntity<AuditPageResponse> listAudit(
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        QueryAuditUseCase.AuditPageResult result =
                queryAuditUseCase.list(
                        new QueryAuditUseCase.QueryAuditCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                actorId,
                                action,
                                from,
                                to,
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(mapper.toPageResponse(result));
    }
}
