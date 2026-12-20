package io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CancelWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CompleteWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CorrectWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.RecordWorkoutSetRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.StartWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateWorkoutSetRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutCorrectionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSetResponse;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(name = "Workout Execution", description = "Execução real de treinos, séries e correções")
@SecurityRequirement(name = "bearerAuth")
public interface WorkoutSessionApiDocs {

    @Operation(
            summary = "Iniciar sessão de treino",
            description =
                    "Inicia uma sessão IN_PROGRESS a partir de uma atribuição ativa e dia da versão"
                            + " publicada, com idempotência por Idempotency-Key e clientId.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Sessão criada/retornada"),
        @ApiResponse(responseCode = "400", description = "Cabeçalho ou payload inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Atribuição de outro aluno"),
        @ApiResponse(
                responseCode = "422",
                description = "Atribuição fora de vigência ou dia inválido")
    })
    ResponseEntity<WorkoutSessionResponse> startSession(
            UUID idempotencyKey,
            StartWorkoutSessionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar minhas sessões de treino",
            description = "Retorna histórico paginado por cursor das sessões do aluno autenticado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de sessões retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<WorkoutSessionPageResponse> listMySessions(
            WorkoutSessionStatus status,
            Instant from,
            Instant to,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Obter detalhe de minha sessão de treino",
            description = "Retorna sessão com séries registradas e histórico de correções.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão retornada com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão pertence a outro aluno"),
        @ApiResponse(responseCode = "404", description = "Sessão não encontrada")
    })
    ResponseEntity<WorkoutSessionResponse> getMySession(
            UUID sessionId, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Registrar série executada na sessão",
            description =
                    "Registra série com idempotência por Idempotency-Key/clientId diferenciando"
                            + " carga nula (não informada) de zero.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Série registrada com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "409", description = "Sessão encerrada ou ordem duplicada"),
        @ApiResponse(responseCode = "422", description = "Carga, reps, duração ou RPE inválidos")
    })
    ResponseEntity<WorkoutSetResponse> recordSet(
            UUID sessionId,
            UUID idempotencyKey,
            RecordWorkoutSetRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar série em sessão em andamento",
            description = "Atualiza dados de uma série usando controle otimista If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Série atualizada com novo ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Sessão ou série não encontrada"),
        @ApiResponse(responseCode = "409", description = "Sessão já encerrada"),
        @ApiResponse(responseCode = "412", description = "Versão stale ou If-Match ausente"),
        @ApiResponse(responseCode = "422", description = "Valores inválidos")
    })
    ResponseEntity<WorkoutSetResponse> updateSet(
            UUID sessionId,
            UUID setId,
            String ifMatch,
            UpdateWorkoutSetRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Remover série em sessão em andamento",
            description = "Remove logicamente uma série em sessão IN_PROGRESS exigindo If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Série removida"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Sessão ou série não encontrada"),
        @ApiResponse(responseCode = "409", description = "Sessão já encerrada"),
        @ApiResponse(responseCode = "412", description = "Versão stale ou If-Match ausente")
    })
    ResponseEntity<Void> deleteSet(
            UUID sessionId,
            UUID setId,
            String ifMatch,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Finalizar sessão de treino",
            description =
                    "Conclui a sessão sob lock transacional, garantindo idempotência e emissão"
                            + " única do evento WorkoutCompleted.v1 na outbox.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão concluída com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "409", description = "Sessão já encerrada por outra requisição")
    })
    ResponseEntity<WorkoutSessionResponse> completeSession(
            UUID sessionId,
            UUID idempotencyKey,
            CompleteWorkoutSessionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Cancelar sessão de treino",
            description =
                    "Cancela a sessão em andamento (excluída de métricas e sem evento"
                            + " WorkoutCompleted.v1).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Sessão cancelada com ETag"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "409", description = "Sessão já concluída ou cancelada")
    })
    ResponseEntity<WorkoutSessionResponse> cancelSession(
            UUID sessionId,
            UUID idempotencyKey,
            CancelWorkoutSessionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Registrar correção auditada pós-fechamento",
            description =
                    "Cria nova revisão auditada em sessão COMPLETED e publica WorkoutCorrected.v1"
                            + " na outbox.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Correção registrada com nova revisão"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Sessão de outro aluno"),
        @ApiResponse(responseCode = "409", description = "Sessão não está concluída"),
        @ApiResponse(responseCode = "412", description = "Versão informada desatualizada"),
        @ApiResponse(responseCode = "422", description = "Motivo ou ajustes inválidos")
    })
    ResponseEntity<WorkoutCorrectionResponse> correctSession(
            UUID sessionId,
            UUID idempotencyKey,
            CorrectWorkoutSessionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar histórico de sessões de treino de um aluno (Coach/Owner)",
            description =
                    "Lista histórico de sessões do aluno para coach com vínculo ativo ou OWNER com"
                            + " MFA, excluindo canceladas por padrão.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Histórico paginado retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Coach sem vínculo ativo ou sem permissão")
    })
    ResponseEntity<WorkoutSessionPageResponse> listStudentSessionsForCoach(
            UUID studentId,
            Instant from,
            Instant to,
            UUID exerciseId,
            Boolean includeCanceled,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);
}
