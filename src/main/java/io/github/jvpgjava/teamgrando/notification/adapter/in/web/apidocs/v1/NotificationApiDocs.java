package io.github.jvpgjava.teamgrando.notification.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPageResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPreferencesResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.UpdateNotificationPreferencesRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

@Tag(
        name = "Notifications",
        description = "Notificações in-app e preferências de comunicação do titular.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface NotificationApiDocs {

    @Operation(summary = "Listar notificações do titular com paginação por cursor")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de notificações retornada"),
        @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    ResponseEntity<NotificationPageResponse> listNotifications(
            boolean unreadOnly, String cursor, Integer limit, AuthenticatedPrincipal principal);

    @Operation(summary = "Marcar notificação do titular como lida")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notificação marcada como lida"),
        @ApiResponse(
                responseCode = "404",
                description = "Notificação inexistente ou de outro titular")
    })
    ResponseEntity<NotificationResponse> markAsRead(
            UUID notificationId, AuthenticatedPrincipal principal);

    @Operation(summary = "Atualizar preferências de notificação do titular")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Preferências atualizadas"),
        @ApiResponse(responseCode = "400", description = "Entrada inválida")
    })
    ResponseEntity<NotificationPreferencesResponse> updatePreferences(
            UpdateNotificationPreferencesRequest request, AuthenticatedPrincipal principal);
}
