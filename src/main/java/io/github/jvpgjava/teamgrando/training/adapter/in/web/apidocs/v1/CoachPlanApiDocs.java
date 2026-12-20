package io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreatePlanRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanSummaryResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanVersionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdatePlanDraftRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "Training Plans", description = "Prescrição versionada de planos de treino pelo coach")
@SecurityRequirement(name = "bearerAuth")
public interface CoachPlanApiDocs {

    @Operation(
            summary = "Listar planos de treino do coach",
            description =
                    "Lista os planos do treinador autenticado (ou de todos/filtrado por coachId"
                            + " para OWNER com MFA) com paginação por cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de planos retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão")
    })
    ResponseEntity<PlanPageResponse> listPlans(
            UUID coachId,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar plano de treino com rascunho inicial",
            description = "Cria um plano de treino e inicializa sua versão DRAFT editável.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Plano criado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos")
    })
    ResponseEntity<PlanSummaryResponse> createPlan(
            CreatePlanRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar rascunho atual do plano",
            description = "Retorna o rascunho editável do plano acompanhado de ETag de versão.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Rascunho retornado com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão para este plano"),
        @ApiResponse(responseCode = "404", description = "Plano não encontrado")
    })
    ResponseEntity<PlanVersionResponse> getDraft(
            UUID planId, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Atualizar rascunho do plano",
            description =
                    "Atualiza dias e exercícios prescritos do rascunho sem alterar versões já"
                            + " publicadas. Exige If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Rascunho atualizado com novo ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão para este plano"),
        @ApiResponse(responseCode = "404", description = "Plano não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão stale ou If-Match ausente"),
        @ApiResponse(responseCode = "422", description = "Ranges, ordens ou exercícios inválidos")
    })
    ResponseEntity<PlanVersionResponse> updateDraft(
            UUID planId,
            String ifMatch,
            UpdatePlanDraftRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Publicar versão imutável do plano",
            description =
                    "Gera uma versão PUBLISHED imutável a partir do rascunho atual de forma"
                            + " idempotente via Idempotency-Key. Bloqueia se mídia obrigatória não"
                            + " estiver READY.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Versão publicada criada/retornada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente ou inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão para este plano"),
        @ApiResponse(responseCode = "404", description = "Plano não encontrado"),
        @ApiResponse(responseCode = "422", description = "Rascunho vazio ou mídia não READY")
    })
    ResponseEntity<PlanVersionResponse> publishPlan(
            UUID planId,
            UUID idempotencyKey,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
