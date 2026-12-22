package io.github.jvpgjava.teamgrando.season.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CloseSeasonRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CloseSeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.CreateSeasonRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.UpdateSeasonRequest;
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
        name = "Admin Seasons",
        description = "Configuração de temporadas, regras versionadas, elos e encerramento")
@SecurityRequirement(name = "bearerAuth")
public interface AdminSeasonApiDocs {

    @Operation(
            summary = "Listar temporadas (administração)",
            description = "Restrito a OWNER com MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Temporadas retornadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo")
    })
    ResponseEntity<List<SeasonResponse>> listAdminSeasons(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar temporada competitiva",
            description =
                    "Cria temporada com intervalo semiaberto [startAt, endAt), sem sobreposição,"
                            + " fuso IANA, elos temáticos e regra versionada. Restrito a OWNER com"
                            + " MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Temporada criada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(
                responseCode = "409",
                description = "Código duplicado ou intervalo sobreposto"),
        @ApiResponse(responseCode = "422", description = "Janela, timezone ou elos inválidos")
    })
    ResponseEntity<SeasonResponse> createSeason(
            CreateSeasonRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar temporada agendada",
            description =
                    "Edita parâmetros enquanto SCHEDULED ou transita estado com controle otimista"
                            + " If-Match. Regras ficam congeladas após ativação.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Temporada atualizada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada"),
        @ApiResponse(
                responseCode = "409",
                description = "Regras congeladas em temporada ativa/encerrada ou sobreposição"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<SeasonResponse> updateSeason(
            UUID seasonId,
            String ifMatch,
            UpdateSeasonRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Encerrar temporada e gerar snapshot imutável",
            description =
                    "Congela ranking denso final em season_snapshot, credita GC apenas se política"
                            + " aprovada e flag ativa, e notifica participantes de forma"
                            + " idempotente (Idempotency-Key). Restrito a OWNER com MFA.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Temporada encerrada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Requer OWNER com MFA ativo"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada"),
        @ApiResponse(responseCode = "409", description = "Janela de revisão ainda em aberto")
    })
    ResponseEntity<CloseSeasonResponse> closeSeason(
            UUID seasonId,
            UUID idempotencyKey,
            CloseSeasonRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
