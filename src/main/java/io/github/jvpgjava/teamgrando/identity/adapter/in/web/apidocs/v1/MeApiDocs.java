package io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MeProfileResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PermissionsResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.SessionResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.UpdateMeProfileRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "Me", description = "Perfil próprio, permissões autoritativas e gestão de sessões.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface MeApiDocs {

    @Operation(summary = "Consultar perfil do titular autenticado com ETag")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Perfil retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<MeProfileResponse> getMe(AuthenticatedPrincipal principal);

    @Operation(summary = "Atualizar nome, locale ou timezone próprio (If-Match obrigatório)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Perfil atualizado"),
        @ApiResponse(responseCode = "400", description = "Entrada inválida ou campo não permitido"),
        @ApiResponse(responseCode = "412", description = "If-Match ausente ou versão desatualizada")
    })
    ResponseEntity<MeProfileResponse> updateMe(
            String ifMatch,
            UpdateMeProfileRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Consultar papéis, capabilities e flags de política do titular")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Permissões retornadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<PermissionsResponse> getPermissions(AuthenticatedPrincipal principal);

    @Operation(summary = "Listar sessões ativas do titular com metadados mascarados")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessões retornadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<SessionResponse>> listSessions(AuthenticatedPrincipal principal);

    @Operation(summary = "Revogar uma sessão específica pertencente ao titular")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Sessão revogada"),
        @ApiResponse(responseCode = "404", description = "Sessão inexistente ou inacessível")
    })
    ResponseEntity<Void> revokeSession(
            UUID sessionId, AuthenticatedPrincipal principal, HttpServletRequest httpRequest);
}
