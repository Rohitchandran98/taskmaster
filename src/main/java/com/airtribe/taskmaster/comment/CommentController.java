package com.airtribe.taskmaster.comment;

import com.airtribe.taskmaster.comment.CommentDtos.CommentRequest;
import com.airtribe.taskmaster.comment.CommentDtos.CommentResponse;
import com.airtribe.taskmaster.common.PageResponse;
import com.airtribe.taskmaster.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tasks/{taskId}/comments")
@Tag(name = "Comments", description = "Discussion on a task")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    @Operation(summary = "List comments on a task (oldest first)")
    public PageResponse<CommentResponse> list(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                              @ParameterObject @PageableDefault(size = 50) Pageable pageable) {
        return commentService.list(taskId, me.id(), pageable);
    }

    @PostMapping
    @Operation(summary = "Add a comment")
    public ResponseEntity<CommentResponse> add(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                               @Valid @RequestBody CommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.add(taskId, me.id(), request.body()));
    }

    @PatchMapping("/{commentId}")
    @Operation(summary = "Edit my comment")
    public CommentResponse edit(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                @PathVariable Long commentId, @Valid @RequestBody CommentRequest request) {
        return commentService.edit(taskId, commentId, me.id(), request.body());
    }

    @DeleteMapping("/{commentId}")
    @Operation(summary = "Delete a comment (author or team owner)")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                       @PathVariable Long commentId) {
        commentService.delete(taskId, commentId, me.id());
        return ResponseEntity.noContent().build();
    }
}
