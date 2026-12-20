package io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreateExerciseRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExercisePageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.ExerciseResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateExerciseRequest;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "Training Catalog", description = "Catálogo de exercícios do Team Grando")
@SecurityRequirement(name = "bearerAuth")
public interface ExerciseCatalogApiDocs {

    @Operation(
            summary = "Listar exercícios do catálogo",
            description =
                    "Lista exercícios ativos (ou arquivados mediante filtro) com suporte a filtros"
                            + " por grupo muscular, modalidade, busca textual e paginação por"
                            + " cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de exercícios retornada"),
        @ApiResponse(responseCode = "400", description = "Parâmetros de filtro/cursor inválidos"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<ExercisePageResponse> listExercises(
            String muscleGroup,
            ExerciseModality modality,
            Boolean includeArchived,
            String q,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar exercício no catálogo",
            description =
                    "Cria um novo exercício validando modalidade, unidade e metadados de mídia"
                            + " licenciada. Restrito a COACH/OWNER.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Exercício criado com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão"),
        @ApiResponse(responseCode = "422", description = "Regra de domínio violada")
    })
    ResponseEntity<ExerciseResponse> createExercise(
            CreateExerciseRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar ou arquivar exercício do catálogo",
            description =
                    "Atualiza metadados ou arquiva o exercício preservando histórico de prescrições"
                            + " publicadas. Exige If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Exercício atualizado com novo ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão"),
        @ApiResponse(responseCode = "404", description = "Exercício não encontrado"),
        @ApiResponse(
                responseCode = "412",
                description = "Versão desatualizada ou If-Match ausente"),
        @ApiResponse(responseCode = "422", description = "Regra de domínio violada")
    })
    ResponseEntity<ExerciseResponse> updateExercise(
            UUID exerciseId,
            String ifMatch,
            UpdateExerciseRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
