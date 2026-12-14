package com.airtribe.taskmaster.attachment;

import com.airtribe.taskmaster.attachment.AttachmentDtos.AttachmentDownload;
import com.airtribe.taskmaster.attachment.AttachmentDtos.AttachmentResponse;
import com.airtribe.taskmaster.common.BadRequestException;
import com.airtribe.taskmaster.common.ForbiddenException;
import com.airtribe.taskmaster.common.NotFoundException;
import com.airtribe.taskmaster.task.Task;
import com.airtribe.taskmaster.task.TaskService;
import com.airtribe.taskmaster.user.User;
import com.airtribe.taskmaster.user.UserService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/** Upload, list, download and delete files on a task. */
@Service
public class AttachmentService {

    private final AttachmentRepository attachments;
    private final FileStorage storage;
    private final TaskService taskService;
    private final UserService userService;

    public AttachmentService(AttachmentRepository attachments, FileStorage storage, TaskService taskService,
                             UserService userService) {
        this.attachments = attachments;
        this.storage = storage;
        this.taskService = taskService;
        this.userService = userService;
    }

    @Transactional
    public AttachmentResponse upload(Long taskId, Long userId, MultipartFile file) {
        Task task = taskService.requireVisible(taskId, userId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        User uploader = userService.require(userId);
        String filename = sanitiseFilename(file.getOriginalFilename());
        String contentType = StringUtils.hasText(file.getContentType())
                ? file.getContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String key;
        try {
            key = storage.store(file.getInputStream());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // remove the file again if the DB insert fails
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.deleteQuietly(key);
                    }
                }
            });
        }
        Attachment saved = attachments.save(new Attachment(task, uploader, filename, contentType, file.getSize(), key));
        return AttachmentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(Long taskId, Long userId) {
        taskService.requireVisible(taskId, userId);
        return attachments.findByTaskIdOrderByCreatedAtAsc(taskId).stream().map(AttachmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AttachmentDownload download(Long taskId, Long attachmentId, Long userId) {
        taskService.requireVisible(taskId, userId);
        Attachment a = require(taskId, attachmentId);
        return new AttachmentDownload(a.getOriginalFilename(), a.getContentType(), a.getSizeBytes(),
                storage.load(a.getStorageKey()));
    }

    @Transactional
    public void delete(Long taskId, Long attachmentId, Long userId) {
        Task task = taskService.requireVisible(taskId, userId);
        Attachment a = require(taskId, attachmentId);
        boolean allowed = a.getUploader().getId().equals(userId) || task.isCreatedBy(userId)
                || taskService.isTeamOwner(task, userId);
        if (!allowed) {
            throw new ForbiddenException("Only the uploader, task creator or team owner can delete an attachment");
        }
        attachments.delete(a);
        String key = a.getStorageKey();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.deleteQuietly(key);
            }
        });
    }

    private Attachment require(Long taskId, Long attachmentId) {
        return attachments.findByIdAndTaskId(attachmentId, taskId)
                .orElseThrow(() -> new NotFoundException("Attachment " + attachmentId + " not found on task " + taskId));
    }

    // keep only the file name and drop control characters
    static String sanitiseFilename(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            name = "file";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
