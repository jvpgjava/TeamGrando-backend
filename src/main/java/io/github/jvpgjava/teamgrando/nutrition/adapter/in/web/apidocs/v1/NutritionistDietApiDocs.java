package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateDietPlanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlanResponse;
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
        name = "Nutritionist Diet Plans",
        description = "Prescrição versionada de planos alimentares por nutricionista habilitado")
@SecurityRequirement(name = "bearerAuth")
public interface NutritionistDietApiDocs {

    @Operation(
            summary = "Criar rascunho de plano alimentar",
            description =
                    "Restrito a profissional com papel NUTRITIONIST, registro profissional"
                            + " informado, flag ADR-08 ativa e consentimento HEALTH_DATA_SHARING"
                            + " vigente do aluno.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Rascunho criado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Sem papel NUTRITIONIST ou consentimento ausente/revogado"),
        @ApiResponse(responseCode = "404", description = "Aluno não encontrado"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos"),
        @ApiResponse(responseCode = "503", description = "Recurso desabilitado pelo gate ADR-08")
    })
    ResponseEntity<DietPlanResponse> createDietPlanDraft(
            CreateDietPlanRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Publicar versão imutável do plano alimentar",
            description =
                    "Publica rascunho de dieta de forma idempotente (Idempotency-Key), tornando a"
                            + " versão visível ao aluno mediante consentimento ativo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Plano alimentar publicado"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description =
                        "Sem papel NUTRITIONIST, outro profissional ou consentimento revogado"),
        @ApiResponse(responseCode = "404", description = "Plano não encontrado"),
        @ApiResponse(responseCode = "409", description = "Plano não está em rascunho"),
        @ApiResponse(responseCode = "503", description = "Recurso desabilitado pelo gate ADR-08")
    })
    ResponseEntity<DietPlanResponse> publishDietPlan(
            UUID dietPlanId,
            UUID idempotencyKey,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
