package com.airtribe.taskmaster.task;

import static com.airtribe.taskmaster.task.TaskSpecifications.assignedTo;
import static com.airtribe.taskmaster.task.TaskSpecifications.createdBy;
import static com.airtribe.taskmaster.task.TaskSpecifications.dueOnOrAfter;
import static com.airtribe.taskmaster.task.TaskSpecifications.dueOnOrBefore;
import static com.airtribe.taskmaster.task.TaskSpecifications.hasPriority;
import static com.airtribe.taskmaster.task.TaskSpecifications.hasStatus;
import static com.airtribe.taskmaster.task.TaskSpecifications.inTeam;
import static com.airtribe.taskmaster.task.TaskSpecifications.matchesText;
import static com.airtribe.taskmaster.task.TaskSpecifications.visibleTo;

import com.airtribe.taskmaster.attachment.AttachmentRepository;
import com.airtribe.taskmaster.attachment.FileStorage;
import com.airtribe.taskmaster.common.BadRequestException;
import com.airtribe.taskmaster.common.ForbiddenException;
import com.airtribe.taskmaster.common.NotFoundException;
import com.airtribe.taskmaster.common.PageResponse;
import com.airtribe.taskmaster.notification.TaskEvent;
import com.airtribe.taskmaster.task.TaskDtos.CreateTaskRequest;
import com.airtribe.taskmaster.task.TaskDtos.TaskFilter;
import com.airtribe.taskmaster.task.TaskDtos.TaskResponse;
import com.airtribe.taskmaster.task.TaskDtos.UpdateTaskRequest;
import com.airtribe.taskmaster.team.Team;
import com.airtribe.taskmaster.team.TeamService;
import com.airtribe.taskmaster.user.User;
import com.airtribe.taskmaster.user.UserRepository;
import com.airtribe.taskmaster.user.UserService;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Task operations and the permission checks for tasks (also used by comments and attachments). */
@Service
public class TaskService {

    // allowed sort fields, anything else is a 400
    private static final Map<String, String> SORTABLE = Map.of(
            "title", "title", "dueDate", "dueDate", "createdAt", "createdAt", "updatedAt", "updatedAt",
            "priority", "priority", "status", "status");

    private final TaskRepository tasks;
    private final UserRepository users;
    private final UserService userService;
    private final TeamService teamService;
    private final ApplicationEventPublisher events;
    private final AttachmentRepository attachments;
    private final FileStorage fileStorage;

    public TaskService(TaskRepository tasks, UserRepository users, UserService userService, TeamService teamService,
                       ApplicationEventPublisher events, AttachmentRepository attachments, FileStorage fileStorage) {
        this.tasks = tasks;
        this.attachments = attachments;
        this.fileStorage = fileStorage;
        this.users = users;
        this.userService = userService;
        this.teamService = teamService;
        this.events = events;
    }

    public boolean canView(Task task, Long userId) {
        if (task.isPersonal()) {
            return task.isCreatedBy(userId) || task.isAssignedTo(userId);
        }
        return teamService.isMember(task.getTeam().getId(), userId);
    }

    public boolean isTeamOwner(Task task, Long userId) {
        return !task.isPersonal() && task.getTeam().isOwnedBy(userId);
    }

    public boolean canModify(Task task, Long userId) {
        return task.isCreatedBy(userId) || task.isAssignedTo(userId) || isTeamOwner(task, userId);
    }

    // returns the task if the user can see it, otherwise 404 (not 403)
    @Transactional(readOnly = true)
    public Task requireVisible(Long taskId, Long userId) {
        Task task = tasks.findWithRefsById(taskId)
                .orElseThrow(() -> new NotFoundException("Task " + taskId + " not found"));
        if (!canView(task, userId)) {
            throw new NotFoundException("Task " + taskId + " not found");
        }
        return task;
    }

    private Task requireModifiable(Long taskId, Long userId) {
        Task task = requireVisible(taskId, userId);
        if (!canModify(task, userId)) {
            throw new ForbiddenException("Only the task's creator, assignee or team owner can modify it");
        }
        return task;
    }

    // assignee must be a team member, or the creator for personal tasks
    private User resolveAssignee(Task task, Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        if (task.isPersonal()) {
            if (!task.isCreatedBy(assigneeId)) {
                throw new BadRequestException("Personal tasks can only be assigned to their creator; "
                        + "create the task in a team to assign it to someone else");
            }
            return task.getCreator();
        }
        if (!teamService.isMember(task.getTeam().getId(), assigneeId)) {
            throw new BadRequestException("Assignee must be a member of team " + task.getTeam().getId());
        }
        return users.findById(assigneeId).orElseThrow(() -> new BadRequestException("Unknown user " + assigneeId));
    }

    @Transactional
    public TaskResponse create(Long userId, CreateTaskRequest req) {
        User creator = userService.require(userId);
        Team team = req.teamId() == null ? null : teamService.requireMembership(req.teamId(), userId).getTeam();
        Task task = new Task(req.title().trim(), blankToNull(req.description()), req.dueDate(), req.priority(),
                creator, team);
        task.setAssignee(resolveAssignee(task, req.assigneeId()));
        tasks.save(task);
        if (task.getAssignee() != null && !task.isAssignedTo(userId)) {
            publish(TaskEvent.Type.TASK_ASSIGNED, task, creator, Set.of(task.getAssignee().getId()),
                    creator.getFullName() + " assigned you \"" + task.getTitle() + "\"");
        }
        return TaskResponse.from(task);
    }

    @Transactional(readOnly = true)
    public TaskResponse get(Long taskId, Long userId) {
        return TaskResponse.from(requireVisible(taskId, userId));
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> list(Long userId, TaskFilter f, Pageable pageable) {
        Specification<Task> spec = Specification.allOf(visibleTo(userId), hasStatus(f.status()),
                hasPriority(f.priority()), assignedTo(f.assigneeId()), createdBy(f.creatorId()), inTeam(f.teamId()),
                dueOnOrAfter(f.dueFrom()), dueOnOrBefore(f.dueTo()), matchesText(f.q()));
        if (f.dueFrom() != null && f.dueTo() != null && f.dueFrom().isAfter(f.dueTo())) {
            throw new BadRequestException("dueFrom must not be after dueTo");
        }
        return PageResponse.of(tasks.findAll(spec, sanitise(pageable)), TaskResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> assignedToMe(Long userId, TaskStatus status, Pageable pageable) {
        Specification<Task> spec = Specification.allOf(visibleTo(userId), assignedTo(userId), hasStatus(status));
        return PageResponse.of(tasks.findAll(spec, sanitise(pageable)), TaskResponse::from);
    }

    @Transactional
    public TaskResponse update(Long taskId, Long userId, UpdateTaskRequest req) {
        Task task = requireModifiable(taskId, userId);
        TaskStatus before = task.getStatus();
        if (req.title() != null) {
            task.setTitle(req.title().trim());
        }
        if (req.description() != null) {
            task.setDescription(blankToNull(req.description()));
        }
        if (req.dueDate() != null) {
            task.setDueDate(req.dueDate());
        }
        if (req.priority() != null) {
            task.setPriority(req.priority());
        }
        if (req.status() != null) {
            task.changeStatus(req.status());
        }
        tasks.saveAndFlush(task);
        User actor = userService.require(userId);
        boolean justCompleted = before != TaskStatus.COMPLETED && task.getStatus() == TaskStatus.COMPLETED;
        publish(justCompleted ? TaskEvent.Type.TASK_COMPLETED : TaskEvent.Type.TASK_UPDATED, task, actor,
                stakeholders(task, userId),
                actor.getFullName() + (justCompleted ? " completed \"" : " updated \"") + task.getTitle() + "\"");
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse complete(Long taskId, Long userId) {
        return update(taskId, userId, new UpdateTaskRequest(null, null, null, TaskStatus.COMPLETED, null));
    }

    @Transactional
    public TaskResponse assign(Long taskId, Long userId, Long assigneeId) {
        Task task = requireModifiable(taskId, userId);
        User previous = task.getAssignee();
        User next = resolveAssignee(task, assigneeId);
        if (Objects.equals(previous == null ? null : previous.getId(), assigneeId)) {
            return TaskResponse.from(task);
        }
        task.setAssignee(next);
        tasks.saveAndFlush(task);
        User actor = userService.require(userId);
        if (next != null && !next.getId().equals(userId)) {
            publish(TaskEvent.Type.TASK_ASSIGNED, task, actor, Set.of(next.getId()),
                    actor.getFullName() + " assigned you \"" + task.getTitle() + "\"");
        }
        if (previous != null && !previous.getId().equals(userId)) {
            publish(TaskEvent.Type.TASK_UNASSIGNED, task, actor, Set.of(previous.getId()),
                    actor.getFullName() + " unassigned you from \"" + task.getTitle() + "\"");
        }
        return TaskResponse.from(task);
    }

    @Transactional
    public void delete(Long taskId, Long userId) {
        Task task = requireVisible(taskId, userId);
        if (!task.isCreatedBy(userId) && !isTeamOwner(task, userId)) {
            throw new ForbiddenException("Only the task's creator or team owner can delete it");
        }
        User actor = userService.require(userId);
        Set<Long> notify = stakeholders(task, userId);
        publish(TaskEvent.Type.TASK_DELETED, task, actor, notify,
                actor.getFullName() + " deleted \"" + task.getTitle() + "\"");
        // comments and attachments are removed by ON DELETE CASCADE, files after commit
        List<String> storageKeys = attachments.findStorageKeysByTaskId(taskId);
        tasks.delete(task);
        if (!storageKeys.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    storageKeys.forEach(fileStorage::deleteQuietly);
                }
            });
        }
    }

    // creator and assignee, except the user who made the change
    public Set<Long> stakeholders(Task task, Long actorId) {
        Set<Long> ids = new HashSet<>();
        Stream.of(task.getCreator(), task.getAssignee()).filter(Objects::nonNull).map(User::getId).forEach(ids::add);
        ids.remove(actorId);
        return ids;
    }

    public void publish(TaskEvent.Type type, Task task, User actor, Set<Long> recipients, String message) {
        if (recipients.isEmpty()) {
            return;
        }
        events.publishEvent(new TaskEvent(type, task.getId(), task.getTitle(), actor.getId(), actor.getFullName(),
                Set.copyOf(recipients), message, Instant.now()));
    }

    // check sort fields and add a tie-breaker
    static Pageable sanitise(Pageable pageable) {
        Sort sort = Sort.unsorted();
        for (Sort.Order order : pageable.getSort()) {
            String property = SORTABLE.get(order.getProperty());
            if (property == null) {
                throw new BadRequestException("Cannot sort by '" + order.getProperty() + "'. Allowed: "
                        + String.join(", ", SORTABLE.keySet().stream().sorted().toList()));
            }
            sort = sort.and(Sort.by(order.getDirection(), property));
        }
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.DESC, "createdAt");
        }
        sort = sort.and(Sort.by(Sort.Direction.DESC, "id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
