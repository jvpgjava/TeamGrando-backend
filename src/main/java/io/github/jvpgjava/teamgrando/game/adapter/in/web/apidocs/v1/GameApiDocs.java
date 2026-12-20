package io.github.jvpgjava.teamgrando.game.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameLevelsResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.LedgerPageResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.WalletResponse;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Gamification Wallet", description = "Carteira de XP, níveis e extrato de Grando Coins")
@SecurityRequirement(name = "bearerAuth")
public interface GameApiDocs {

    @Operation(
            summary = "Consultar minha carteira e nível",
            description =
                    "Retorna XP líquido, nível atual, faixas do próximo nível e saldos"
                        + " autoritativos de Grando Coins (disponível, reservado e devedor) e PS.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Carteira retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<WalletResponse> getMyWallet(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar meu extrato do ledger",
            description =
                    "Lista lançamentos append-only de XP, GC e PS paginados por cursor, com filtro"
                            + " opcional por tipo de ativo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de lançamentos retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<LedgerPageResponse> getMyLedger(
            GameAssetType assetType,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar tabela versionada de níveis",
            description = "Retorna política de faixas de XP por nível e bônus único de novo nível.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Tabela de níveis retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<GameLevelsResponse> getLevels(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);
}
