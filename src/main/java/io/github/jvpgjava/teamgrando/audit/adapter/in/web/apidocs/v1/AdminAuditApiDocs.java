package io.github.jvpgjava.teamgrando.audit.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1.AuditPageResponse;
import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Admin Audit",
        description =
                "Consulta paginada da trilha append-only de auditoria (metadados minimizados).")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface AdminAuditApiDocs {

    @Operation(
            summary = "Listar eventos de auditoria com filtros allowlist e cursor (OWNER com MFA)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de auditoria retornada"),
        @ApiResponse(responseCode = "400", description = "Filtro ou cursor inválido"),
        @ApiResponse(responseCode = "403", description = "Acesso restrito a OWNER com MFA ativo")
    })
    ResponseEntity<AuditPageResponse> listAudit(
            UUID actorId,
            String action,
            Instant from,
            Instant to,
            String cursor,
            Integer limit,
            AuthenticatedPrincipal principal);
}
