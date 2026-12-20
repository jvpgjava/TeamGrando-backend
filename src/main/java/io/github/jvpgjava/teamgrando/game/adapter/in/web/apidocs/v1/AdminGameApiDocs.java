package io.github.jvpgjava.teamgrando.game.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.ActivateGameRuleRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.CreateGameRuleRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.CreateReversalRequest;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameRuleResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.ReversalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Admin Gamification",
        description = "Regras versionadas de economia e reversões auditadas")
@SecurityRequirement(name = "bearerAuth")
public interface AdminGameApiDocs {

    @Operation(
            summary = "Listar regras versionadas de gamificação",
            description =
                    "Lista regras ativas, rascunhos e substituídas. Restrito a OWNER com MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Regras listadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo")
    })
    ResponseEntity<List<GameRuleResponse>> listRules(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar rascunho de regra de gamificação",
            description =
                    "Cria nova versão DRAFT de regra para um tipo de evento. Restrito a OWNER com"
                            + " MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Regra criada em DRAFT"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "422", description = "Deltas ou limites inválidos")
    })
    ResponseEntity<GameRuleResponse> createRule(
            CreateGameRuleRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Ativar regra versionada para eventos futuros",
            description =
                    "Ativa uma regra DRAFT a partir de activeFrom (presente ou futuro),"
                            + " substituindo a regra anterior sem retroatividade. Exige"
                            + " Idempotency-Key.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Regra ativada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Regra não encontrada"),
        @ApiResponse(responseCode = "409", description = "Regra não está em DRAFT"),
        @ApiResponse(responseCode = "422", description = "activeFrom retroativo")
    })
    ResponseEntity<GameRuleResponse> activateRule(
            UUID ruleId,
            UUID idempotencyKey,
            ActivateGameRuleRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Registrar reversão auditada de lançamento no ledger",
            description =
                    "Reverte total ou parcialmente um lançamento positivo original, recalculando"
                            + " nível/saldo (com saldo devedor separado para GC se necessário) e"
                            + " notificando o aluno afetado. Exige Idempotency-Key.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Reversão registrada"),
        @ApiResponse(
                responseCode = "400",
                description = "Idempotency-Key ausente ou payload inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Lançamento original não encontrado"),
        @ApiResponse(
                responseCode = "422",
                description = "Valor excede saldo original ou motivo ausente")
    })
    ResponseEntity<ReversalResponse> createReversal(
            UUID idempotencyKey,
            CreateReversalRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
