package com.airtribe.taskmaster.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.airtribe.taskmaster.ai.TaskSummaryInput.CommentLine;
import com.airtribe.taskmaster.task.TaskPriority;
import com.airtribe.taskmaster.task.TaskStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleBasedTaskSummaryServiceTest {

    final RuleBasedTaskSummaryService service = new RuleBasedTaskSummaryService();
    final LocalDate today = LocalDate.of(2026, 3, 10);

    @Test
    void summarisesStateOwnerDeadlineAndDiscussion() {
        var input = new TaskSummaryInput("Release v2", "Cut the release branch. Then tag it.", TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH, today.plusDays(2), "Dana", "Platform", 3, 1,
                List.of(new CommentLine("Eli", "Branch is cut"), new CommentLine("Dana", "Starting")), today);
        String s = service.summarize(input);
        assertThat(s).contains("\"Release v2\" is in progress (high priority) in team Platform.")
                .contains("Assigned to Dana.")
                .contains("due in 2 days")
                .contains("Goal: Cut the release branch.")
                .contains("3 comments so far. Latest from Eli: \"Branch is cut\"")
                .contains("1 attachment.");
    }

    @Test
    void reportsOverdueAndUnassigned() {
        var input = new TaskSummaryInput("Pay invoice", null, TaskStatus.OPEN, TaskPriority.URGENT,
                today.minusDays(1), null, null, 0, 0, List.of(), today);
        String s = service.summarize(input);
        assertThat(s).contains("Nobody is assigned yet.").contains("overdue by 1 day.").doesNotContain("comment");
    }

    @Test
    void completedTasksDoNotTalkAboutDeadlines() {
        var input = new TaskSummaryInput("Done thing", null, TaskStatus.COMPLETED, TaskPriority.LOW,
                today.minusDays(5), "Al", null, 0, 0, List.of(), today);
        assertThat(service.summarize(input)).contains("has been completed").doesNotContain("overdue");
    }

    @Test
    void draftsDescriptionWithAcceptanceCriteria() {
        String d = service.draftDescription("Set up CI", "use GitHub Actions");
        assertThat(d).startsWith("Goal: Set up CI.").contains("Context: use GitHub Actions").contains("- [ ] ");
    }
}
