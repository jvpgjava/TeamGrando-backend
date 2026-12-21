package io.github.jvpgjava.teamgrando.habit.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.CreateHabitTemplateRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinPageResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitTemplateResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ResolveAppealRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ResolveAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ReviewCheckinRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ReviewResultResponse;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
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
        name = "Admin Habits & Reviews",
        description = "Templates administrativos, fila de revisão com ACL mínima e recursos")
@SecurityRequirement(name = "bearerAuth")
public interface AdminHabitApiDocs {

    @Operation(
            summary = "Criar template inclusivo de hábito",
            description =
                    "Cria novo template de hábito (OWNER com MFA ou COACH). Templates com prova"
                            + " obrigatória devem oferecer alternativa acessível.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Template criado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão ou OWNER sem MFA"),
        @ApiResponse(responseCode = "409", description = "Código de template duplicado"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos ou sem alternativa")
    })
    ResponseEntity<HabitTemplateResponse> createTemplate(
            CreateHabitTemplateRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar fila de revisão de evidências",
            description =
                    "Lista check-ins pendentes (ou filtrados por status) respeitando vínculo"
                            + " ativo coach-aluno (OWNER com MFA vê fila global) e concedendo ACL"
                            + " mínima de leitura das evidências ao revisor autorizado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Fila retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão de revisão")
    })
    ResponseEntity<HabitCheckinPageResponse> listReviewQueue(
            CheckinStatus status,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Revisar ou revogar check-in de hábito",
            description =
                    "Registra decisão auditada (APPROVE, REJECT ou REVOKE) de forma idempotente."
                            + " Aprovações concedem XP/GC via evento e revogações disparam"
                            + " compensação automática no ledger.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Revisão registrada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Sem permissão ou coach sem vínculo ativo com o aluno"),
        @ApiResponse(responseCode = "404", description = "Check-in não encontrado"),
        @ApiResponse(responseCode = "409", description = "Transição de estado inválida")
    })
    ResponseEntity<ReviewResultResponse> reviewCheckin(
            UUID checkinId,
            UUID idempotencyKey,
            ReviewCheckinRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Resolver recurso de revisão de hábito",
            description =
                    "Resolve recurso aberto como UPHELD (restaura APPROVED e notifica) ou DENIED"
                            + " com trilha auditada e idempotente.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Recurso resolvido"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Sem permissão ou coach sem vínculo ativo com o aluno"),
        @ApiResponse(responseCode = "404", description = "Recurso não encontrado"),
        @ApiResponse(responseCode = "409", description = "Recurso já encerrado")
    })
    ResponseEntity<ResolveAppealResponse> resolveAppeal(
            UUID appealId,
            UUID idempotencyKey,
            ResolveAppealRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
