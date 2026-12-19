package io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaEnrollResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaVerifyRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.MfaVerifyResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "MFA",
        description = "Cadastro e verificação TOTP (RFC 6238) com códigos de recuperação.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface MfaApiDocs {

    @Operation(summary = "Iniciar cadastro de fator MFA TOTP (segredo exibido uma única vez)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Segredo TOTP gerado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "409", description = "MFA já ativo")
    })
    ResponseEntity<MfaEnrollResponse> enroll(
            AuthenticatedPrincipal principal, HttpServletRequest httpRequest);

    @Operation(summary = "Verificar código TOTP, ativar MFA e emitir códigos de recuperação")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "MFA ativado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "422", description = "Código OTP inválido")
    })
    ResponseEntity<MfaVerifyResponse> verify(
            MfaVerifyRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);
}
