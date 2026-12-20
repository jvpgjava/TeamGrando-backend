package io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreateAssignmentRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateAssignmentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "Training Assignments", description = "Atribuição de versões publicadas de treino")
@SecurityRequirement(name = "bearerAuth")
public interface TrainingAssignmentApiDocs {

    @Operation(
            summary = "Atribuir versão publicada de plano a um aluno",
            description =
                    "Vincula uma versão PUBLISHED ao aluno ativo respeitando vínculo coach-aluno,"
                            + " vigência e política de substituição. Exige Idempotency-Key.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Atribuição criada com ETag"),
        @ApiResponse(
                responseCode = "400",
                description = "Idempotency-Key ausente ou payload inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Coach sem vínculo ativo ou sem permissão"),
        @ApiResponse(responseCode = "404", description = "Versão de plano não encontrada"),
        @ApiResponse(
                responseCode = "422",
                description = "Aluno inativo, versão não publicada ou vigência inválida")
    })
    ResponseEntity<TrainingAssignmentResponse> createAssignment(
            UUID idempotencyKey,
            CreateAssignmentRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar vigência ou status da atribuição",
            description =
                    "Atualiza vigência, notas ou revogação de uma atribuição preservando a versão"
                            + " imutável atribuída. Exige If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Atribuição atualizada com novo ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem vínculo ativo ou permissão"),
        @ApiResponse(responseCode = "404", description = "Atribuição não encontrada"),
        @ApiResponse(responseCode = "412", description = "Versão stale ou If-Match ausente"),
        @ApiResponse(responseCode = "422", description = "Vigência inválida")
    })
    ResponseEntity<TrainingAssignmentResponse> updateAssignment(
            UUID assignmentId,
            String ifMatch,
            UpdateAssignmentRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar meus planos de treino atribuídos",
            description =
                    "Retorna as atribuições do aluno autenticado com os dias e exercícios da"
                            + " versão exata publicada, paginadas por cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de atribuições retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<TrainingAssignmentPageResponse> listMyTrainingPlans(
            Boolean activeOnly,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);
}
