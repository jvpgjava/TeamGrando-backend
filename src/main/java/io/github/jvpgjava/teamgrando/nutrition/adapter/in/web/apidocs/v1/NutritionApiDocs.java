package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.ConfirmLabelScanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.ConfirmLabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateLabelScanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateMealLogRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlansResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.LabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.NutritionSummaryResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.UpdateMealLogRequest;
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
        name = "Nutrition Diary & Label Scans",
        description = "Catálogo de alimentos, diário alimentar, resumo neutro, rótulos e dietas")
@SecurityRequirement(name = "bearerAuth")
public interface NutritionApiDocs {

    @Operation(
            summary = "Consultar catálogo de alimentos",
            description =
                    "Lista alimentos do catálogo e rótulos confirmados do próprio aluno com"
                            + " paginação por cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de alimentos retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<FoodPageResponse> searchFoods(
            String q,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Listar meus registros alimentares",
            description = "Lista entradas ativas do diário alimentar do aluno por intervalo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de registros retornada"),
        @ApiResponse(responseCode = "400", description = "Cursor inválido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<MealLogPageResponse> listMyMealLogs(
            LocalDate from,
            LocalDate to,
            String cursor,
            Integer limit,
            @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Registrar item no diário alimentar",
            description =
                    "Persiste snapshot imutável do alimento com cálculo decimal proporcional por"
                            + " porção, preservando campos desconhecidos como nulos.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Registro alimentar criado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Alimento privado de outro usuário"),
        @ApiResponse(responseCode = "404", description = "Alimento não encontrado"),
        @ApiResponse(responseCode = "422", description = "Unidade incompatível ou dados inválidos")
    })
    ResponseEntity<MealLogResponse> createMealLog(
            CreateMealLogRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Editar registro alimentar",
            description =
                    "Atualiza porção, unidade, refeição ou observação com controle otimista"
                            + " If-Match, recalculando valores proporcionais.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Registro alimentar atualizado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Registro de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Registro não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<MealLogResponse> updateMealLog(
            UUID mealLogId,
            String ifMatch,
            UpdateMealLogRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Excluir registro alimentar",
            description =
                    "Remove registro alimentar do aluno com verificação de versão If-Match,"
                            + " excluindo-o imediatamente dos resumos.")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Registro removido"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Registro de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Registro não encontrado"),
        @ApiResponse(responseCode = "412", description = "Versão desatualizada no If-Match"),
        @ApiResponse(responseCode = "428", description = "Cabeçalho If-Match ausente ou inválido")
    })
    ResponseEntity<Void> deleteMealLog(
            UUID mealLogId,
            String ifMatch,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar resumo nutricional diário neutro",
            description =
                    "Retorna totais aritméticos do dia indicando explicitamente campos ausentes"
                            + " (nunca convertendo desconhecido em zero) e referência opcional da"
                            + " dieta profissional ativa.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumo diário retornado"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<NutritionSummaryResponse> getMyNutritionSummary(
            LocalDate date, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Iniciar leitura ou entrada manual de rótulo nutricional",
            description =
                    "Cria registro idempotente de rótulo a partir de imagem READY privada (ou modo"
                            + " manual quando OCR de IA estiver indisponível/desligado), sem"
                            + " inventar valores.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Leitura criada"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Imagem pertence a outro aluno"),
        @ApiResponse(responseCode = "422", description = "Imagem não READY ou tipo inválido")
    })
    ResponseEntity<LabelScanResponse> createLabelScan(
            UUID idempotencyKey,
            CreateLabelScanRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar estado de leitura de rótulo",
            description = "Retorna estado e campos detectados/pendentes do rótulo do aluno.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Leitura retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Leitura de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Leitura não encontrada")
    })
    ResponseEntity<LabelScanResponse> getMyLabelScan(
            UUID scanId, @Parameter(hidden = true) AuthenticatedPrincipal principal);

    @Operation(
            summary = "Confirmar manualmente valores de rótulo nutricional",
            description =
                    "Requer revisão humana explícita de unidade, porção e nutrientes antes de"
                            + " persistir o alimento confirmado de forma idempotente.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Rótulo confirmado e alimento salvo"),
        @ApiResponse(responseCode = "400", description = "Idempotency-Key ausente"),
        @ApiResponse(responseCode = "401", description = "Não autenticado"),
        @ApiResponse(responseCode = "403", description = "Leitura de outro aluno"),
        @ApiResponse(responseCode = "404", description = "Leitura não encontrada"),
        @ApiResponse(responseCode = "409", description = "Leitura já finalizada")
    })
    ResponseEntity<ConfirmLabelScanResponse> confirmLabelScan(
            UUID scanId,
            UUID idempotencyKey,
            ConfirmLabelScanRequest request,
            @Parameter(hidden = true) AuthenticatedPrincipal principal,
            @Parameter(hidden = true) HttpServletRequest httpRequest);

    @Operation(
            summary = "Consultar meus planos alimentares publicados",
            description =
                    "Retorna histórico versionado de dietas publicadas por nutricionista"
                            + " habilitado quando a flag ADR-08 e o consentimento"
                            + " HEALTH_DATA_SHARING estiverem ativos.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Planos retornados"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<DietPlansResponse> listMyDietPlans(
            @Parameter(hidden = true) AuthenticatedPrincipal principal);
}
