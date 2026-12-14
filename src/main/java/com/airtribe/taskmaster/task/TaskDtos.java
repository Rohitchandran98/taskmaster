package com.airtribe.taskmaster.task;

import com.airtribe.taskmaster.user.UserDtos.UserSummary;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public final class TaskDtos {

    private TaskDtos() {
    }

    public record CreateTaskRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 4000) String description,
            @FutureOrPresent LocalDate dueDate,
            TaskPriority priority,
            Long teamId,
            Long assigneeId) {
    }

    // null fields are not changed, assignment has its own endpoint
    public record UpdateTaskRequest(
            @Size(min = 1, max = 200) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String title,
            @Size(max = 4000) String description,
            LocalDate dueDate,
            TaskStatus status,
            TaskPriority priority) {
    }

    // null assigneeId unassigns the task
    public record AssignTaskRequest(Long assigneeId) {
    }

    // query params for GET /tasks, all optional
    public record TaskFilter(
            TaskStatus status,
            TaskPriority priority,
            Long assigneeId,
            Long creatorId,
            Long teamId,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @Size(max = 100) String q) {
    }

    public record TeamRef(Long id, String name) {
    }

    public record TaskResponse(Long id, String title, String description, LocalDate dueDate, TaskStatus status,
                               TaskPriority priority, boolean overdue, UserSummary creator, UserSummary assignee,
                               TeamRef team, Instant completedAt, Instant createdAt, Instant updatedAt) {

        public static TaskResponse from(Task t) {
            boolean overdue = t.getDueDate() != null && t.getStatus() != TaskStatus.COMPLETED
                    && t.getDueDate().isBefore(LocalDate.now());
            TeamRef team = t.getTeam() == null ? null : new TeamRef(t.getTeam().getId(), t.getTeam().getName());
            return new TaskResponse(t.getId(), t.getTitle(), t.getDescription(), t.getDueDate(), t.getStatus(),
                    t.getPriority(), overdue, UserSummary.from(t.getCreator()), UserSummary.from(t.getAssignee()),
                    team, t.getCompletedAt(), t.getCreatedAt(), t.getUpdatedAt());
        }
    }
}
