package com.airtribe.taskmaster.comment;

import com.airtribe.taskmaster.comment.CommentDtos.CommentResponse;
import com.airtribe.taskmaster.common.ForbiddenException;
import com.airtribe.taskmaster.common.NotFoundException;
import com.airtribe.taskmaster.common.PageResponse;
import com.airtribe.taskmaster.notification.TaskEvent;
import com.airtribe.taskmaster.task.Task;
import com.airtribe.taskmaster.task.TaskService;
import com.airtribe.taskmaster.user.User;
import com.airtribe.taskmaster.user.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Comments on tasks. Anyone who can see the task can comment. */
@Service
public class CommentService {

    private final CommentRepository comments;
    private final TaskService taskService;
    private final UserService userService;

    public CommentService(CommentRepository comments, TaskService taskService, UserService userService) {
        this.comments = comments;
        this.taskService = taskService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> list(Long taskId, Long userId, Pageable pageable) {
        taskService.requireVisible(taskId, userId);
        Pageable oldestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("createdAt").ascending().and(Sort.by("id")));
        return PageResponse.of(comments.findByTaskId(taskId, oldestFirst), CommentResponse::from);
    }

    @Transactional
    public CommentResponse add(Long taskId, Long userId, String body) {
        Task task = taskService.requireVisible(taskId, userId);
        User author = userService.require(userId);
        Comment comment = comments.save(new Comment(task, author, body.trim()));
        taskService.publish(TaskEvent.Type.COMMENT_ADDED, task, author, taskService.stakeholders(task, userId),
                author.getFullName() + " commented on \"" + task.getTitle() + "\"");
        return CommentResponse.from(comment);
    }

    @Transactional
    public CommentResponse edit(Long taskId, Long commentId, Long userId, String body) {
        taskService.requireVisible(taskId, userId);
        Comment comment = require(taskId, commentId);
        if (!comment.getAuthor().getId().equals(userId)) {
            throw new ForbiddenException("Only the author can edit a comment");
        }
        comment.setBody(body.trim());
        comments.flush();
        return CommentResponse.from(comment);
    }

    @Transactional
    public void delete(Long taskId, Long commentId, Long userId) {
        Task task = taskService.requireVisible(taskId, userId);
        Comment comment = require(taskId, commentId);
        if (!comment.getAuthor().getId().equals(userId) && !taskService.isTeamOwner(task, userId)) {
            throw new ForbiddenException("Only the author or the team owner can delete a comment");
        }
        comments.delete(comment);
    }

    private Comment require(Long taskId, Long commentId) {
        return comments.findByIdAndTaskId(commentId, taskId)
                .orElseThrow(() -> new NotFoundException("Comment " + commentId + " not found on task " + taskId));
    }
}
