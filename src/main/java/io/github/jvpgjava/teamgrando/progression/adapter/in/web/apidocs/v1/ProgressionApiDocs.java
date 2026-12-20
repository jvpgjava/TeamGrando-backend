package io.github.jvpgjava.teamgrando.progression.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ProgressionOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Progression",
        description = "Métricas de evolução, séries temporais, comparações e PRs")
@SecurityRequirement(name = "bearerAuth")
public interface ProgressionApiDocs {

    @Operation(
            summary = "Consultar minha progressão de treino",
            description =
                    "Retorna séries temporais, comparações entre sessões comparáveis, volume"
                            + " (excluindo aquecimento/canceladas/cargas desconhecidas) e PRs do"
                            + " aluno autenticado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Relatório de progressão retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Exercício não encontrado"),
        @ApiResponse(responseCode = "422", description = "Intervalo de datas inválido")
    })
    ResponseEntity<ProgressionOverviewResponse> getMyProgression(
            UUID exerciseId,
            LocalDate from,
            LocalDate to,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Consultar progressão de treino de um aluno (Coach/Owner)",
            description =
                    "Retorna evolução analítica do aluno para treinador com vínculo ativo ou OWNER"
                            + " com MFA ativo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Relatório de progressão retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Coach sem vínculo ativo ou sem permissão"),
        @ApiResponse(responseCode = "404", description = "Exercício não encontrado"),
        @ApiResponse(responseCode = "422", description = "Intervalo de datas inválido")
    })
    ResponseEntity<ProgressionOverviewResponse> getStudentProgressionForCoach(
            UUID studentId,
            UUID exerciseId,
            LocalDate from,
            LocalDate to,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);
}
