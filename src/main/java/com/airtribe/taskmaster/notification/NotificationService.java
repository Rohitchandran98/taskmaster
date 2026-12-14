package com.airtribe.taskmaster.notification;

import com.airtribe.taskmaster.config.AppProperties;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Keeps the open SSE connections per user and pushes task events to them. Works for a single instance only. */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    // what the client gets (without the recipient list)
    public record Notification(TaskEvent.Type type, Long taskId, String taskTitle, Long actorId, String actorName,
                               String message, Instant occurredAt) {
    }

    private final Map<Long, Set<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final long timeoutMillis;

    public NotificationService(AppProperties properties) {
        this.timeoutMillis = properties.notifications().emitterTimeout().toMillis();
    }

    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        Set<SseEmitter> mine = emitters.computeIfAbsent(userId, id -> new CopyOnWriteArraySet<>());
        mine.add(emitter);
        Runnable remove = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("userId", userId)));
        } catch (IOException e) {
            removeEmitter(userId, emitter);
        }
        return emitter;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onTaskEvent(TaskEvent event) {
        Notification payload = new Notification(event.type(), event.taskId(), event.taskTitle(), event.actorId(),
                event.actorName(), event.message(), event.occurredAt());
        for (Long recipient : event.recipientIds()) {
            for (SseEmitter emitter : emitters.getOrDefault(recipient, Set.of())) {
                try {
                    emitter.send(SseEmitter.event().name(event.type().name()).data(payload));
                } catch (IOException | IllegalStateException e) {
                    log.debug("Dropping dead SSE connection for user {}", recipient);
                    removeEmitter(recipient, emitter);
                }
            }
        }
    }

    // keep-alive so proxies don't drop idle connections
    @Scheduled(fixedDelayString = "${taskmaster.notifications.heartbeat-interval}")
    public void heartbeat() {
        emitters.forEach((userId, set) -> set.forEach(emitter -> {
            try {
                emitter.send(SseEmitter.event().comment("keep-alive"));
            } catch (IOException | IllegalStateException e) {
                removeEmitter(userId, emitter);
            }
        }));
    }

    public int connectionCount(Long userId) {
        return emitters.getOrDefault(userId, Set.of()).size();
    }

    private void removeEmitter(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, set) -> {
            set.remove(emitter);
            return set.isEmpty() ? null : set;
        });
    }
}
