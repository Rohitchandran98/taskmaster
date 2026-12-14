package com.airtribe.taskmaster.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.airtribe.taskmaster.config.AppProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {

    final NotificationService service = new NotificationService(new AppProperties(
            new AppProperties.Jwt("x", Duration.ofHours(1), "t"), new AppProperties.Storage("x"),
            new AppProperties.Notifications(Duration.ofMinutes(5), Duration.ofSeconds(25))));

    @Test
    void tracksConnectionsPerUser() {
        service.subscribe(1L);
        service.subscribe(1L);
        service.subscribe(2L);
        assertThat(service.connectionCount(1L)).isEqualTo(2);
        assertThat(service.connectionCount(2L)).isEqualTo(1);
        assertThat(service.connectionCount(3L)).isZero();
    }

    @Test
    void eventsForUsersWithoutConnectionsAreIgnored() {
        service.onTaskEvent(new TaskEvent(TaskEvent.Type.TASK_UPDATED, 1L, "t", 1L, "A", Set.of(99L), "m",
                Instant.now()));
        service.heartbeat();
        assertThat(service.connectionCount(99L)).isZero();
    }
}
