package io.github.jvpgjava.teamgrando.reward.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CancelRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CreateRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionPageResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardCatalogResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Rewards & Redemptions",
        description =
                "Catálogo de recompensas não-monetárias e fluxo de reserva/resgate com Grando"
                        + " Coins (gate ADR-07)")
@SecurityRequirement(name = "bearerAuth")
public interface RewardApiDocs {

    @Operation(
            summary = "Consultar catálogo de recompensas ativas",
            description =
                    "Retorna flag rewardsEnabled (ADR-07), cashPrizesEnabled (sempre false) e"
                            + " itens ativos no catálogo. Quando rewardsEnabled=false, retorna"
                            + " lista vazia.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Catálogo retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<RewardCatalogResponse> listCatalog();

    @Operation(
            summary = "Solicitar reserva e resgate de recompensa",
            description =
                    "Reserva atomicamente saldo GC e estoque de produto ativo com Idempotency-Key."
                            + " O servidor calcula preço e estado; PIX/prêmios em dinheiro são"
                            + " vedados. Retorna 503 enquanto gate ADR-07 estiver desativado.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Resgate reservado com sucesso"),
        @ApiResponse(
                responseCode = "400",
                description = "Idempotency-Key ausente ou dados inválidos"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Produto não encontrado"),
        @ApiResponse(
                responseCode = "409",
                description =
                        "Estoque insuficiente, dívida ativa, limite por aluno ou indisponível"),
        @ApiResponse(responseCode = "422", description = "Saldo GC insuficiente ou regra violada"),
        @ApiResponse(
                responseCode = "503",
                description = "Módulo de recompensas desativado pelo gate ADR-07")
    })
    ResponseEntity<RedemptionResponse> requestRedemption(
            UUID idempotencyKey,
            CreateRedemptionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar meus resgates",
            description =
                    "Retorna histórico paginado por cursor dos resgates do aluno autenticado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de resgates retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<RedemptionPageResponse> listMyRedemptions(
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar detalhe de um resgate do aluno",
            description = "Retorna o resgate solicitado apenas se pertencer ao aluno autenticado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resgate retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Resgate pertence a outro aluno (BOLA)"),
        @ApiResponse(responseCode = "404", description = "Resgate não encontrado")
    })
    ResponseEntity<RedemptionResponse> getMyRedemption(
            UUID redemptionId, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Cancelar resgate próprio em estado RESERVED",
            description =
                    "Cancela resgate ainda não aprovado/entregue, devolvendo GC reservado e"
                            + " estoque de forma idempotente (Idempotency-Key).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resgate cancelado"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Resgate pertence a outro aluno"),
        @ApiResponse(responseCode = "404", description = "Resgate não encontrado"),
        @ApiResponse(responseCode = "409", description = "Resgate não está mais em estado RESERVED")
    })
    ResponseEntity<RedemptionResponse> cancelMyRedemption(
            UUID redemptionId,
            UUID idempotencyKey,
            CancelRedemptionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
