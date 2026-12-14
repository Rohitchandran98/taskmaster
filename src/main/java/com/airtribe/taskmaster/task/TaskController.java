package com.airtribe.taskmaster.task;

import com.airtribe.taskmaster.common.PageResponse;
import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.task.TaskDtos.AssignTaskRequest;
import com.airtribe.taskmaster.task.TaskDtos.CreateTaskRequest;
import com.airtribe.taskmaster.task.TaskDtos.TaskFilter;
import com.airtribe.taskmaster.task.TaskDtos.TaskResponse;
import com.airtribe.taskmaster.task.TaskDtos.UpdateTaskRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tasks")
@Tag(name = "Tasks", description = "Task CRUD, assignment, filtering, sorting and search")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping
    @Operation(summary = "Create a task (personal, or in a team I belong to)")
    public ResponseEntity<TaskResponse> create(@AuthenticationPrincipal AuthUser me,
                                               @Valid @RequestBody CreateTaskRequest request) {
        TaskResponse task = taskService.create(me.id(), request);
        return ResponseEntity.created(URI.create("/api/v1/tasks/" + task.id())).body(task);
    }

    @GetMapping
    @Operation(summary = "List/search tasks visible to me",
            description = "Filters: status, priority, assigneeId, creatorId, teamId, dueFrom, dueTo (yyyy-MM-dd), "
                    + "q (text in title/description). Paging: page, size (max 100). "
                    + "Sort: sort=dueDate,asc (title, dueDate, createdAt, updatedAt, priority, status).")
    public PageResponse<TaskResponse> list(@AuthenticationPrincipal AuthUser me,
                                           @ParameterObject @Valid TaskFilter filter,
                                           @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return taskService.list(me.id(), filter, pageable);
    }

    @GetMapping("/assigned-to-me")
    @Operation(summary = "Tasks assigned to me")
    public PageResponse<TaskResponse> assignedToMe(@AuthenticationPrincipal AuthUser me,
                                                   @RequestParam(required = false) TaskStatus status,
                                                   @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return taskService.assignedToMe(me.id(), status, pageable);
    }

    @GetMapping("/{taskId}")
    @Operation(summary = "Get a task")
    public TaskResponse get(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId) {
        return taskService.get(taskId, me.id());
    }

    @PatchMapping("/{taskId}")
    @Operation(summary = "Update a task (only the fields sent are changed)")
    public TaskResponse update(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                               @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.update(taskId, me.id(), request);
    }

    @PutMapping("/{taskId}/assignee")
    @Operation(summary = "Assign the task to a team member ({\"assigneeId\": null} unassigns)")
    public TaskResponse assign(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                               @RequestBody AssignTaskRequest request) {
        return taskService.assign(taskId, me.id(), request.assigneeId());
    }

    @PostMapping("/{taskId}/complete")
    @Operation(summary = "Mark the task as completed")
    public TaskResponse complete(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId) {
        return taskService.complete(taskId, me.id());
    }

    @DeleteMapping("/{taskId}")
    @Operation(summary = "Delete a task (creator or team owner)")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId) {
        taskService.delete(taskId, me.id());
        return ResponseEntity.noContent().build();
    }
}
