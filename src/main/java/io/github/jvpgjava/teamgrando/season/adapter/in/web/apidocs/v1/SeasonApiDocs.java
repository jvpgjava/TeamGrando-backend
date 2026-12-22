package io.github.jvpgjava.teamgrando.season.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.MySeasonStatusResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.OptInParticipationRequest;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.RankingPageResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonParticipationResponse;
import io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1.SeasonResponse;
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
        name = "Seasons & Ranking",
        description = "Temporadas competitivas saudáveis, elos temáticos, opt-in e ranking denso")
@SecurityRequirement(name = "bearerAuth")
public interface SeasonApiDocs {

    @Operation(
            summary = "Listar temporadas",
            description = "Lista temporadas agendadas, ativas, em fechamento e encerradas.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Temporadas retornadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<SeasonResponse>> listSeasons(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar ranking da temporada",
            description =
                    "Retorna ranking por dense rank (empates na mesma posição) com paginação"
                            + " estável, exibindo apenas apelido seguro, nível, elo e PS de"
                            + " participantes opt-in (ou snapshot congelado após encerramento).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página do ranking retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada")
    })
    ResponseEntity<RankingPageResponse> getRanking(
            UUID seasonId,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar minha situação na temporada",
            description =
                    "Retorna pontuação sazonal (PS), elo atual, próximo elo, estado de opt-in e"
                            + " snapshot final (quando encerrada).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Situação do aluno retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada")
    })
    ResponseEntity<MySeasonStatusResponse> getMySeasonStatus(
            UUID seasonId, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Ativar participação (opt-in) no ranking da temporada",
            description =
                    "Habilita visibilidade do aluno no ranking da temporada com apelido seguro.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Participação ativada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada"),
        @ApiResponse(responseCode = "409", description = "Temporada já encerrada"),
        @ApiResponse(responseCode = "422", description = "Apelido inválido")
    })
    ResponseEntity<SeasonParticipationResponse> optIn(
            UUID seasonId,
            OptInParticipationRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Ocultar participação (opt-out) no ranking da temporada",
            description =
                    "Remove imediatamente a visibilidade do aluno no ranking público da temporada,"
                            + " preservando o acompanhamento neutro individual.")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Participação ocultada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Temporada não encontrada"),
        @ApiResponse(responseCode = "409", description = "Temporada já encerrada")
    })
    ResponseEntity<Void> optOut(
            UUID seasonId,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
