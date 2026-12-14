package com.airtribe.taskmaster.notification;

import com.airtribe.taskmaster.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "Real-time task notifications over Server-Sent Events")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Open an SSE stream of notifications for the current user",
            description = "Events: TASK_ASSIGNED, TASK_UNASSIGNED, TASK_UPDATED, TASK_COMPLETED, TASK_DELETED, "
                    + "COMMENT_ADDED. Browsers using EventSource may pass the JWT as ?access_token=...")
    public SseEmitter stream(@AuthenticationPrincipal AuthUser me) {
        return notificationService.subscribe(me.id());
    }
}
