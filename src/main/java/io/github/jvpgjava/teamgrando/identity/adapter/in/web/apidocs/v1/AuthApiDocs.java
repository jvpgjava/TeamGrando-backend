package io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AcceptInvitationRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AcceptInvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AuthTokensResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.GenericAcceptedResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.LoginRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.LogoutRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PasswordResetConfirmRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PasswordResetRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.RefreshRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Authentication",
        description = "Autenticação, refresh rotativo, convites e redefinição de senha.")
public interface AuthApiDocs {

    @Operation(
            summary = "Autenticar conta e iniciar sessão",
            description =
                    "Valida credenciais (e OTP/recovery quando MFA ativo). Em clientes web grava"
                            + " cookie HttpOnly de refresh e cookie CSRF; com X-Client-Transport:"
                            + " mobile retorna refreshToken no corpo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Autenticação concluída"),
        @ApiResponse(responseCode = "401", description = "Credenciais inválidas"),
        @ApiResponse(responseCode = "403", description = "MFA obrigatório"),
        @ApiResponse(responseCode = "429", description = "Limite de tentativas excedido")
    })
    ResponseEntity<AuthTokensResponse> login(
            LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse);

    @Operation(
            summary = "Rotacionar token de refresh e emitir novo JWT",
            description =
                    "Detecta replay de refresh rotacionado e revoga toda a família de sessões."
                            + " Exige Origin + X-XSRF-TOKEN no transporte web cookie.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão rotacionada"),
        @ApiResponse(responseCode = "401", description = "Refresh inválido, expirado ou replay"),
        @ApiResponse(responseCode = "403", description = "Origem ou CSRF inválido / conta suspensa")
    })
    ResponseEntity<AuthTokensResponse> refresh(
            RefreshRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse);

    @Operation(summary = "Encerrar sessão atual e revogar refresh")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Sessão encerrada"),
        @ApiResponse(responseCode = "403", description = "Origem ou CSRF inválido")
    })
    ResponseEntity<Void> logout(
            LogoutRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse);

    @Operation(summary = "Aceitar convite de aluno, definir senha e registrar consentimentos")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta ativada"),
        @ApiResponse(responseCode = "401", description = "Convite inválido, expirado ou já usado"),
        @ApiResponse(
                responseCode = "422",
                description = "Política de senha, idade ou termos não atendida")
    })
    ResponseEntity<AcceptInvitationResponse> acceptInvitation(
            AcceptInvitationRequest request, HttpServletRequest httpRequest);

    @Operation(
            summary = "Solicitar redefinição de senha",
            description = "Retorna resposta genérica para evitar enumeração de contas.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Solicitação aceita"),
        @ApiResponse(responseCode = "429", description = "Limite de solicitações excedido")
    })
    ResponseEntity<GenericAcceptedResponse> requestPasswordReset(
            PasswordResetRequest request, HttpServletRequest httpRequest);

    @Operation(summary = "Redefinir senha com token de uso único e revogar sessões ativas")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Senha alterada e sessões revogadas"),
        @ApiResponse(responseCode = "401", description = "Token inválido ou expirado"),
        @ApiResponse(responseCode = "422", description = "Senha fora da política")
    })
    ResponseEntity<Void> resetPassword(
            PasswordResetConfirmRequest request, HttpServletRequest httpRequest);
}
