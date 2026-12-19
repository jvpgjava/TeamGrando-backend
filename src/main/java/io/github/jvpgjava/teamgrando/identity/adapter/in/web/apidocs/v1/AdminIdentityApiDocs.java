package io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AdminAccountResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CoachAssignmentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreateCoachAssignmentRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreateStudentRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.InvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentPageResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentSummaryResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.UpdateAdminAccountRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Admin Identity",
        description = "Gestão de alunos, convites, contas e vínculos coach-aluno.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface AdminIdentityApiDocs {

    @Operation(summary = "Listar alunos com paginação por cursor (escopo OWNER ou COACH vinculado)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página retornada"),
        @ApiResponse(responseCode = "403", description = "Sem permissão ou MFA pendente")
    })
    ResponseEntity<StudentPageResponse> listStudents(
            String cursor, Integer limit, AuthenticatedPrincipal principal);

    @Operation(summary = "Consultar aluno por ID (OWNER ou COACH com vínculo ativo)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Aluno retornado"),
        @ApiResponse(responseCode = "403", description = "Sem permissão"),
        @ApiResponse(responseCode = "404", description = "Aluno inexistente ou fora do vínculo")
    })
    ResponseEntity<StudentSummaryResponse> getStudent(
            UUID studentId, AuthenticatedPrincipal principal);

    @Operation(summary = "Cadastrar conta de aluno pendente de ativação (OWNER com MFA)")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Aluno criado"),
        @ApiResponse(responseCode = "400", description = "Payload inválido ou campo proibido"),
        @ApiResponse(responseCode = "403", description = "Apenas OWNER com MFA ativo"),
        @ApiResponse(responseCode = "409", description = "E-mail já cadastrado")
    })
    ResponseEntity<StudentSummaryResponse> createStudent(
            CreateStudentRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Emitir convite de uso único (24h) para aluno pendente")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Convite emitido"),
        @ApiResponse(responseCode = "404", description = "Aluno não encontrado"),
        @ApiResponse(responseCode = "409", description = "Conta já ativada")
    })
    ResponseEntity<InvitationResponse> inviteStudent(
            UUID studentId, AuthenticatedPrincipal principal, HttpServletRequest httpRequest);

    @Operation(
            summary = "Suspender/reativar conta ou alterar papéis (OWNER, If-Match obrigatório)",
            description = "Protege o último OWNER ativo contra suspensão ou rebaixamento.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conta atualizada"),
        @ApiResponse(responseCode = "409", description = "Último OWNER protegido"),
        @ApiResponse(responseCode = "412", description = "If-Match ausente ou desatualizado")
    })
    ResponseEntity<AdminAccountResponse> updateAccount(
            UUID accountId,
            String ifMatch,
            UpdateAdminAccountRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Criar vínculo coach-aluno com vigência (OWNER)")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Vínculo criado"),
        @ApiResponse(responseCode = "409", description = "Vínculo ativo duplicado"),
        @ApiResponse(responseCode = "422", description = "Coach, aluno ou vigência inválidos")
    })
    ResponseEntity<CoachAssignmentResponse> createCoachAssignment(
            CreateCoachAssignmentRequest request,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Revogar vínculo coach-aluno imediatamente (OWNER)")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Vínculo revogado"),
        @ApiResponse(responseCode = "404", description = "Vínculo não encontrado")
    })
    ResponseEntity<Void> revokeCoachAssignment(
            UUID assignmentId, AuthenticatedPrincipal principal, HttpServletRequest httpRequest);
}
