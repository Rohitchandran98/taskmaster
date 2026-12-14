package com.airtribe.taskmaster.notification;

import java.time.Instant;
import java.util.Set;

// Sent to the recipients over SSE after the transaction commits.
public record TaskEvent(Type type, Long taskId, String taskTitle, Long actorId, String actorName,
                        Set<Long> recipientIds, String message, Instant occurredAt) {

    public enum Type {
        TASK_ASSIGNED, TASK_UNASSIGNED, TASK_UPDATED, TASK_COMPLETED, TASK_DELETED, COMMENT_ADDED
    }
}
