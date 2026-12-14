package com.airtribe.taskmaster.attachment;

import com.airtribe.taskmaster.user.UserDtos.UserSummary;
import java.time.Instant;

public final class AttachmentDtos {

    private AttachmentDtos() {
    }

    public record AttachmentResponse(Long id, Long taskId, String filename, String contentType, long sizeBytes,
                                     UserSummary uploadedBy, Instant createdAt, String downloadUrl) {
        static AttachmentResponse from(Attachment a) {
            Long taskId = a.getTask().getId();
            return new AttachmentResponse(a.getId(), taskId, a.getOriginalFilename(), a.getContentType(),
                    a.getSizeBytes(), UserSummary.from(a.getUploader()), a.getCreatedAt(),
                    "/api/v1/tasks/" + taskId + "/attachments/" + a.getId() + "/download");
        }
    }

    public record AttachmentDownload(String filename, String contentType, long sizeBytes,
                                     org.springframework.core.io.Resource content) {
    }
}
