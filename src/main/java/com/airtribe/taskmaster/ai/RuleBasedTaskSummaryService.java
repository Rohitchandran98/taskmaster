package com.airtribe.taskmaster.ai;

import com.airtribe.taskmaster.task.TaskStatus;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

// Builds the summary from the task fields with simple rules, no external calls.
public class RuleBasedTaskSummaryService implements TaskSummaryService {

    private static final int EXCERPT = 120;

    @Override
    public String summarize(TaskSummaryInput in) {
        List<String> parts = new ArrayList<>();
        String status = switch (in.status()) {
            case OPEN -> "is open";
            case IN_PROGRESS -> "is in progress";
            case COMPLETED -> "has been completed";
        };
        parts.add("\"" + in.title() + "\" " + status + " (" + in.priority().name().toLowerCase() + " priority)"
                + (in.teamName() != null ? " in team " + in.teamName() : "") + ".");
        parts.add(in.assigneeName() != null ? "Assigned to " + in.assigneeName() + "." : "Nobody is assigned yet.");
        if (in.dueDate() != null && in.status() != TaskStatus.COMPLETED) {
            long days = ChronoUnit.DAYS.between(in.today(), in.dueDate());
            if (days < 0) {
                parts.add("It is overdue by " + plural(-days, "day") + ".");
            } else if (days == 0) {
                parts.add("It is due today.");
            } else {
                parts.add("It is due in " + plural(days, "day") + " (" + in.dueDate() + ").");
            }
        }
        if (in.description() != null && !in.description().isBlank()) {
            parts.add("Goal: " + excerpt(firstSentence(in.description())));
        }
        if (in.commentCount() > 0) {
            String latest = in.recentComments().isEmpty() ? "" : " Latest from " + in.recentComments().get(0).author()
                    + ": \"" + excerpt(in.recentComments().get(0).body()) + "\"";
            parts.add(plural(in.commentCount(), "comment") + " so far." + latest);
        }
        if (in.attachmentCount() > 0) {
            parts.add(plural(in.attachmentCount(), "attachment") + ".");
        }
        return String.join(" ", parts);
    }

    @Override
    public String draftDescription(String title, String notes) {
        StringBuilder sb = new StringBuilder();
        sb.append("Goal: ").append(title.trim()).append(".\n\n");
        if (notes != null && !notes.isBlank()) {
            sb.append("Context: ").append(notes.trim()).append("\n\n");
        }
        sb.append("Acceptance criteria:\n")
                .append("- [ ] The outcome described above is delivered\n")
                .append("- [ ] Changes are reviewed by a teammate\n")
                .append("- [ ] Stakeholders are informed and the task is marked completed");
        return sb.toString();
    }

    @Override
    public String name() {
        return "rule-based";
    }

    private static String firstSentence(String text) {
        String t = text.strip();
        int end = t.indexOf(". ");
        return end > 0 ? t.substring(0, end + 1) : t;
    }

    private static String excerpt(String text) {
        String t = text.strip().replaceAll("\\s+", " ");
        return t.length() <= EXCERPT ? t : t.substring(0, EXCERPT - 3) + "...";
    }

    private static String plural(long n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
