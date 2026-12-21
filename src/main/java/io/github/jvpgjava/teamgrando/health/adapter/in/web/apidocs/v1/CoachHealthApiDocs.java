package io.github.jvpgjava.teamgrando.health.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.SharedHealthSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Coach & Nutritionist Shared Health",
        description = "Resumo temporal de campos de saúde explicitamente autorizados pelo aluno")
@SecurityRequirement(name = "bearerAuth")
public interface CoachHealthApiDocs {

    @Operation(
            summary = "Consultar resumo compartilhado de saúde do aluno",
            description =
                    "Retorna exclusivamente os campos explicitamente autorizados pelo aluno"
                            + " (sharedFields) no intervalo solicitado, exigindo gate ADR-08,"
                            + " consentimento HEALTH_DATA_SHARING vigente e vínculo ativo de"
                            + " treinador ou papel NUTRITIONIST. Todo acesso é auditado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumo compartilhado retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(
                responseCode = "403",
                description = "Sem permissão, sem vínculo ativo ou consentimento revogado"),
        @ApiResponse(responseCode = "404", description = "Aluno não encontrado"),
        @ApiResponse(responseCode = "422", description = "Intervalo de datas inválido"),
        @ApiResponse(responseCode = "503", description = "Compartilhamento desligado pelo ADR-08")
    })
    ResponseEntity<SharedHealthSummaryResponse> getSharedHealthSummary(
            UUID studentId,
            LocalDate from,
            LocalDate to,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
