package com.airtribe.taskmaster.ai;

import com.airtribe.taskmaster.ai.AiDtos.SummaryResponse;
import com.airtribe.taskmaster.ai.TaskSummaryInput.CommentLine;
import com.airtribe.taskmaster.attachment.AttachmentRepository;
import com.airtribe.taskmaster.comment.CommentRepository;
import com.airtribe.taskmaster.task.Task;
import com.airtribe.taskmaster.task.TaskService;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/** Collects the task data the user is allowed to see and passes it to the summary service. */
@Service
public class TaskInsightsService {

    private final TaskService taskService;
    private final CommentRepository comments;
    private final AttachmentRepository attachments;
    private final TaskSummaryService summaryService;
    private final Clock clock;

    public TaskInsightsService(TaskService taskService, CommentRepository comments, AttachmentRepository attachments,
                               TaskSummaryService summaryService, Clock clock) {
        this.taskService = taskService;
        this.comments = comments;
        this.attachments = attachments;
        this.summaryService = summaryService;
        this.clock = clock;
    }

    public SummaryResponse summarize(Long taskId, Long userId) {
        TaskSummaryInput input = snapshot(taskId, userId);
        String summary = summaryService.summarize(input);
        return new SummaryResponse(taskId, summary, summaryService.name(), clock.instant());
    }

    // plain snapshot so the summary service never touches JPA entities
    TaskSummaryInput snapshot(Long taskId, Long userId) {
        Task t = taskService.requireVisible(taskId, userId);
        var recent = comments.findTop5ByTaskIdOrderByCreatedAtDesc(taskId).stream()
                .map(c -> new CommentLine(c.getAuthor().getFullName(), c.getBody())).toList();
        return new TaskSummaryInput(t.getTitle(), t.getDescription(), t.getStatus(), t.getPriority(), t.getDueDate(),
                t.getAssignee() == null ? null : t.getAssignee().getFullName(),
                t.getTeam() == null ? null : t.getTeam().getName(),
                comments.countByTaskId(taskId), attachments.countByTaskId(taskId), recent, LocalDate.now(clock));
    }

    public AiDtos.DescriptionDraftResponse draftDescription(String title, String notes) {
        return new AiDtos.DescriptionDraftResponse(summaryService.draftDescription(title, notes), summaryService.name());
    }
}
