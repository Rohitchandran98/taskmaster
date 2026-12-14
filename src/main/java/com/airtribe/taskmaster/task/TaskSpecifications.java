package com.airtribe.taskmaster.task;

import com.airtribe.taskmaster.team.TeamMembership;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

// JPA filters for the task list, every query starts with visibleTo
public final class TaskSpecifications {

    private TaskSpecifications() {
    }

    // my personal tasks (created or assigned) plus all tasks in my teams
    public static Specification<Task> visibleTo(Long userId) {
        return (root, query, cb) -> {
            Subquery<Long> myTeams = query.subquery(Long.class);
            var m = myTeams.from(TeamMembership.class);
            myTeams.select(m.get("team").get("id")).where(cb.equal(m.get("user").get("id"), userId));

            var team = root.join("team", JoinType.LEFT);
            var assignee = root.join("assignee", JoinType.LEFT);
            var personalAndMine = cb.and(cb.isNull(team.get("id")),
                    cb.or(cb.equal(root.get("creator").get("id"), userId), cb.equal(assignee.get("id"), userId)));
            return cb.or(personalAndMine, team.get("id").in(myTeams));
        };
    }

    public static Specification<Task> hasStatus(TaskStatus status) {
        return status == null ? null : (root, q, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Task> hasPriority(TaskPriority priority) {
        return priority == null ? null : (root, q, cb) -> cb.equal(root.get("priority"), priority);
    }

    public static Specification<Task> assignedTo(Long assigneeId) {
        return assigneeId == null ? null : (root, q, cb) -> cb.equal(root.get("assignee").get("id"), assigneeId);
    }

    public static Specification<Task> createdBy(Long creatorId) {
        return creatorId == null ? null : (root, q, cb) -> cb.equal(root.get("creator").get("id"), creatorId);
    }

    public static Specification<Task> inTeam(Long teamId) {
        return teamId == null ? null : (root, q, cb) -> cb.equal(root.get("team").get("id"), teamId);
    }

    public static Specification<Task> dueOnOrAfter(LocalDate from) {
        return from == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("dueDate"), from);
    }

    public static Specification<Task> dueOnOrBefore(LocalDate to) {
        return to == null ? null : (root, q, cb) -> cb.lessThanOrEqualTo(root.get("dueDate"), to);
    }

    // case-insensitive search in title or description, LIKE wildcards are escaped
    public static Specification<Task> matchesText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String pattern = "%" + text.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, q, cb) -> cb.or(
                cb.like(cb.lower(root.get("title")), pattern, '\\'),
                cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern, '\\'));
    }
}
