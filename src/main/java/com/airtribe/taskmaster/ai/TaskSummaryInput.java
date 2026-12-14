package com.airtribe.taskmaster.ai;

import com.airtribe.taskmaster.task.TaskPriority;
import com.airtribe.taskmaster.task.TaskStatus;
import java.time.LocalDate;
import java.util.List;

// Plain copy of the task data, so summary code does not depend on JPA entities.
public record TaskSummaryInput(String title, String description, TaskStatus status, TaskPriority priority,
                               LocalDate dueDate, String assigneeName, String teamName, long commentCount,
                               long attachmentCount, List<CommentLine> recentComments, LocalDate today) {

    public record CommentLine(String author, String body) {
    }
}
