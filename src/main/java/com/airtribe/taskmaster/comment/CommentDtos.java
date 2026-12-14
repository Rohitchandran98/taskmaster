package com.airtribe.taskmaster.comment;

import com.airtribe.taskmaster.user.UserDtos.UserSummary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class CommentDtos {

    private CommentDtos() {
    }

    public record CommentRequest(@NotBlank @Size(max = 2000) String body) {
    }

    public record CommentResponse(Long id, Long taskId, UserSummary author, String body, boolean edited,
                                  Instant createdAt, Instant updatedAt) {
        static CommentResponse from(Comment c) {
            return new CommentResponse(c.getId(), c.getTask().getId(), UserSummary.from(c.getAuthor()), c.getBody(),
                    c.getUpdatedAt().isAfter(c.getCreatedAt()), c.getCreatedAt(), c.getUpdatedAt());
        }
    }
}
