package io.github.jvpgjava.teamgrando.habit.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.CreateHabitGoalRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinPageResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitGoalResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitTemplateResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.OpenAppealRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.SubmitCheckinRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.UpdateHabitGoalRequest;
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

@Tag(name = "Habits", description = "Templates inclusivos, metas pessoais, check-ins e recursos")
@SecurityRequirement(name = "bearerAuth")
public interface HabitApiDocs {

    @Operation(
            summary = "Listar templates inclusivos de hábitos",
            description =
                    "Retorna templates ativos de hábitos com políticas de evidência e alternativas"
                            + " acessíveis.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Templates retornados"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<HabitTemplateResponse>> listTemplates(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Listar minhas metas de hábitos",
            description = "Retorna metas de hábitos do aluno autenticado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Metas retornadas"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<HabitGoalResponse>> listMyHabits(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar meta pessoal de hábito",
            description =
                    "Cria uma meta pessoal a partir de um template ativo com fuso horário IANA e"
                            + " janela de datas.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Meta criada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "404", description = "Template não encontrado"),
        @ApiResponse(responseCode = "422", description = "Fuso horário ou intervalo inválido")
    })
    ResponseEntity<HabitGoalResponse> createMyHabit(
            CreateHabitGoalRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar meta pessoal de hábito",
            description =
                    "Atualiza título, fuso horário, status ou data final da meta com controle"
                            + " otimista via cabeçalho If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Meta atualizada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Meta pertence a outro aluno"),
        @ApiResponse(responseCode = "404", description = "Meta não encontrada"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<HabitGoalResponse> updateMyHabit(
            UUID habitId,
            String ifMatch,
            UpdateHabitGoalRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Registrar check-in de hábito",
            description =
                    "Registra check-in idempotente no período local do hábito, validando evidência"
                            + " READY ou alternativa acessível sem exigir foto corporal.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Check-in registrado"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Meta ou evidência de outro usuário"),
        @ApiResponse(responseCode = "404", description = "Meta ou evidência não encontrada"),
        @ApiResponse(responseCode = "409", description = "Check-in duplicado no mesmo período"),
        @ApiResponse(responseCode = "422", description = "Evidência não READY ou dados inválidos")
    })
    ResponseEntity<HabitCheckinResponse> submitCheckin(
            UUID habitId,
            UUID idempotencyKey,
            SubmitCheckinRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar meus check-ins de hábitos",
            description =
                    "Lista check-ins do aluno autenticado paginados por cursor, com filtro opcional"
                            + " por meta.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Check-ins retornados"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<HabitCheckinPageResponse> listMyCheckins(
            UUID goalId,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Abrir recurso para check-in rejeitado ou revogado",
            description =
                    "Permite ao aluno contestar uma revisão negativa ou revogação de forma"
                            + " idempotente.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Recurso aberto"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Check-in pertence a outro aluno"),
        @ApiResponse(responseCode = "404", description = "Check-in não encontrado"),
        @ApiResponse(
                responseCode = "409",
                description = "Status não permite recurso ou já existe recurso aberto")
    })
    ResponseEntity<HabitAppealResponse> openAppeal(
            UUID checkinId,
            UUID idempotencyKey,
            OpenAppealRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
