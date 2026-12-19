package io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.ConsentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreatePrivacyRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.PrivacyRequestResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.RecordConsentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Privacy & Consents",
        description = "Consentimentos LGPD e pedidos de exportação/exclusão.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface ConsentAndPrivacyApiDocs {

    @Operation(summary = "Listar histórico de consentimentos do titular")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Consentimentos retornados"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<ConsentResponse>> listConsents(AuthenticatedPrincipal principal);

    @Operation(summary = "Registrar ou revogar consentimento granular")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Consentimento registrado"),
        @ApiResponse(responseCode = "422", description = "Gate de saúde/idade impede operação")
    })
    ResponseEntity<ConsentResponse> recordConsent(
            RecordConsentRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(
            summary =
                    "Solicitar exportação ou exclusão de dados (Idempotency-Key UUID obrigatório)")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Pedido registrado"),
        @ApiResponse(responseCode = "200", description = "Replay idempotente retornado"),
        @ApiResponse(
                responseCode = "409",
                description = "Idempotency-Key reutilizada com corpo diferente")
    })
    ResponseEntity<PrivacyRequestResponse> createPrivacyRequest(
            UUID idempotencyKey,
            CreatePrivacyRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Consultar pedido de privacidade do titular")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Pedido retornado"),
        @ApiResponse(responseCode = "404", description = "Pedido inexistente ou de outro titular")
    })
    ResponseEntity<PrivacyRequestResponse> getPrivacyRequest(
            UUID requestId, AuthenticatedPrincipal principal);
}
