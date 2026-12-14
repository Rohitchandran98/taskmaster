package com.airtribe.taskmaster.attachment;

import com.airtribe.taskmaster.attachment.AttachmentDtos.AttachmentDownload;
import com.airtribe.taskmaster.attachment.AttachmentDtos.AttachmentResponse;
import com.airtribe.taskmaster.security.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/tasks/{taskId}/attachments")
@Tag(name = "Attachments", description = "Files attached to a task")
public class AttachmentController {

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a file (multipart field name: file)")
    public ResponseEntity<AttachmentResponse> upload(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                                     @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attachmentService.upload(taskId, me.id(), file));
    }

    @GetMapping
    @Operation(summary = "List a task's attachments")
    public List<AttachmentResponse> list(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId) {
        return attachmentService.list(taskId, me.id());
    }

    @GetMapping("/{attachmentId}/download")
    @Operation(summary = "Download an attachment's content")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                             @PathVariable Long attachmentId) {
        AttachmentDownload d = attachmentService.download(taskId, attachmentId, me.id());
        // always sent as a download so an uploaded HTML file can't run in the browser
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(d.filename(), StandardCharsets.UTF_8).build();
        MediaType type;
        try {
            type = MediaType.parseMediaType(d.contentType());
        } catch (IllegalArgumentException e) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(type)
                .contentLength(d.sizeBytes())
                .body(d.content());
    }

    @DeleteMapping("/{attachmentId}")
    @Operation(summary = "Delete an attachment (uploader, task creator or team owner)")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long taskId,
                                       @PathVariable Long attachmentId) {
        attachmentService.delete(taskId, attachmentId, me.id());
        return ResponseEntity.noContent().build();
    }
}
