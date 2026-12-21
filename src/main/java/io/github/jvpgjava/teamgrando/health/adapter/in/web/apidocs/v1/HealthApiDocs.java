package io.github.jvpgjava.teamgrando.health.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.CreateHealthGoalRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.CreateMeasurementRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.GoalReflectionResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.HealthGoalResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementPageResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.RecordGoalReflectionRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.UpdateHealthGoalRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.UpdateMeasurementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Health Measurements & Private Goals",
        description = "Medidas opcionais privadas, metas pessoais e reflexões neutras")
@SecurityRequirement(name = "bearerAuth")
public interface HealthApiDocs {

    @Operation(
            summary = "Listar minhas medidas voluntárias",
            description =
                    "Retorna série temporal privada de medidas opcionais paginada por cursor, sem"
                            + " classificação corporal nem exposição social.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de medidas retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<MeasurementPageResponse> listMyMeasurements(
            LocalDate from,
            LocalDate to,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Registrar medida voluntária opcional",
            description =
                    "Permite informar qualquer subconjunto de métricas (ou nenhuma métrica"
                            + " numérica) com validação física de plausibilidade, método, fonte e"
                            + " escopo granular de compartilhamento (privado por padrão).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Medida registrada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "422", description = "Valor fora da faixa física plausível")
    })
    ResponseEntity<MeasurementResponse> createMeasurement(
            CreateMeasurementRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Editar medida voluntária",
            description =
                    "Atualiza métricas, observação ou campos compartilhados com controle otimista"
                            + " If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Medida atualizada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Registro de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Registro não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<MeasurementResponse> updateMeasurement(
            UUID measurementId,
            String ifMatch,
            UpdateMeasurementRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Excluir medida voluntária",
            description =
                    "Remove medida do aluno com verificação de versão If-Match, retirando-a"
                            + " imediatamente do histórico e de resumos compartilhados.")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Medida removida"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Registro de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Registro não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<Void> deleteMeasurement(
            UUID measurementId,
            String ifMatch,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Listar meus objetivos pessoais privados",
            description =
                    "Retorna objetivos privados do aluno com progresso temporal neutro e contagem"
                            + " de reflexões, sem ranking nem classificação corporal.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Objetivos retornados"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<List<HealthGoalResponse>> listMyGoals(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Criar objetivo pessoal privado",
            description =
                    "Cria objetivo estritamente privado (numérico ou qualitativo), nunca premiado"
                            + " por mudança corporal.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Objetivo criado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos")
    })
    ResponseEntity<HealthGoalResponse> createGoal(
            CreateHealthGoalRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Atualizar objetivo pessoal privado",
            description =
                    "Edita título, alvo privado, status ou data alvo com controle otimista"
                            + " If-Match.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Objetivo atualizado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Objetivo de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Objetivo não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<HealthGoalResponse> updateGoal(
            UUID goalId,
            String ifMatch,
            UpdateHealthGoalRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Registrar reflexão voluntária sobre objetivo",
            description =
                    "Registra reflexão idempotente (Idempotency-Key). Opcionalmente emite crédito"
                            + " neutro de reflexão (limitado pelo cap diário global), nunca"
                            + " penalizando ausência nem premiando números corporais.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Reflexão registrada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Objetivo pertence a outro aluno"),
        @ApiResponse(responseCode = "404", description = "Objetivo não encontrado"),
        @ApiResponse(responseCode = "422", description = "Texto da reflexão inválido")
    })
    ResponseEntity<GoalReflectionResponse> recordGoalReflection(
            UUID goalId,
            UUID idempotencyKey,
            RecordGoalReflectionRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);
}
