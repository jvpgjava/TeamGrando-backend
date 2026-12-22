package io.github.jvpgjava.teamgrando.reward.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.CreateRewardProductRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionPageResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RedemptionResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.RewardProductResponse;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.TransitionRedemptionRequest;
import io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1.UpdateRewardProductRequest;
import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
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
        name = "Admin Rewards",
        description =
                "Gestão administrativa de catálogo de recompensas e fila de fulfillment (OWNER +"
                        + " MFA)")
@SecurityRequirement(name = "bearerAuth")
public interface AdminRewardApiDocs {

    @Operation(
            summary = "Listar todos os produtos de recompensa (admin)",
            description =
                    "Inclui rascunhos, ativos, pausados e arquivados. Restrito a OWNER + MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Produtos retornados"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo")
    })
    ResponseEntity<List<RewardProductResponse>> listAdminProducts(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar produto de recompensa",
            description =
                    "Cadastra benefício digital, perk interno, brinde físico ou voucher de parceiro"
                            + " (vedado PIX/prêmio em dinheiro). Restrito a OWNER + MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Produto criado com ETag"),
        @ApiResponse(responseCode = "400", description = "Payload inválido ou tipo vedado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "409", description = "Código de produto já cadastrado"),
        @ApiResponse(responseCode = "422", description = "Preço, estoque ou validade inválidos")
    })
    ResponseEntity<RewardProductResponse> createProduct(
            CreateRewardProductRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar produto de recompensa",
            description =
                    "Atualiza preço, estoque, status ou janela de validade com controle otimista"
                            + " If-Match e registro no ledger de movimentação de estoque.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Produto atualizado com novo ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Produto não encontrado"),
        @ApiResponse(responseCode = "412", description = "If-Match ausente ou versão obsoleta"),
        @ApiResponse(responseCode = "422", description = "Valores de atualização inválidos")
    })
    ResponseEntity<RewardProductResponse> updateProduct(
            UUID productId,
            String ifMatch,
            UpdateRewardProductRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar fila de resgates (admin)",
            description = "Lista resgates filtráveis por status com paginação por cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de resgates retornada"),
        @ApiResponse(responseCode = "400", description = "Filtro ou cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo")
    })
    ResponseEntity<RedemptionPageResponse> listAdminRedemptions(
            RedemptionStatus status,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Transitar estado de um resgate",
            description =
                    "Aprova (APPROVED), conclui com débito definitivo (FULFILLED), rejeita"
                            + " (REJECTED), cancela (CANCELLED) ou marca falha de entrega (FAILED)"
                            + " com devolução atômica de GC e estoque e Idempotency-Key.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Transição aplicada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente ou inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Resgate não encontrado"),
        @ApiResponse(responseCode = "409", description = "Transição inválida para o estado atual"),
        @ApiResponse(responseCode = "422", description = "Motivo obrigatório ausente ou inválido")
    })
    ResponseEntity<RedemptionResponse> transitionRedemption(
            UUID redemptionId,
            UUID idempotencyKey,
            TransitionRedemptionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
