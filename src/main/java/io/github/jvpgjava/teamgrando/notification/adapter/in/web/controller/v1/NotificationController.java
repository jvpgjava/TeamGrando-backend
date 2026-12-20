package io.github.jvpgjava.teamgrando.notification.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.apidocs.v1.NotificationApiDocs;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPageResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPreferencesResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.UpdateNotificationPreferencesRequest;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.mapper.v1.NotificationHttpMapper;
import io.github.jvpgjava.teamgrando.notification.application.port.in.NotificationUseCase;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public final class NotificationController implements NotificationApiDocs {

    private final NotificationUseCase notificationUseCase;
    private final NotificationHttpMapper mapper;

    public NotificationController(
            NotificationUseCase notificationUseCase, NotificationHttpMapper mapper) {
        this.notificationUseCase = notificationUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/notifications")
    public ResponseEntity<NotificationPageResponse> listNotifications(
            @RequestParam(required = false, defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPageResponse(
                        notificationUseCase.listMyNotifications(
                                new NotificationUseCase.ListNotificationsQuery(
                                        principal.accountId(),
                                        unreadOnly,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PatchMapping("/notifications/{id}")
    public ResponseEntity<NotificationResponse> markAsRead(
            @PathVariable("id") UUID notificationId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toNotificationResponse(
                        notificationUseCase.markAsRead(principal.accountId(), notificationId)));
    }

    @Override
    @PatchMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferencesResponse> updatePreferences(
            @Valid @RequestBody UpdateNotificationPreferencesRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toPreferencesResponse(
                        notificationUseCase.updateMyPreferences(
                                new NotificationUseCase.UpdatePreferencesCommand(
                                        principal.accountId(),
                                        request.inAppEnabled(),
                                        request.emailEnabled()))));
    }
}
