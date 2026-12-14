package com.airtribe.taskmaster.attachment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    @EntityGraph(attributePaths = "uploader")
    List<Attachment> findByTaskIdOrderByCreatedAtAsc(Long taskId);

    @EntityGraph(attributePaths = "uploader")
    Optional<Attachment> findByIdAndTaskId(Long id, Long taskId);

    @Query("select a.storageKey from Attachment a where a.task.id = :taskId")
    List<String> findStorageKeysByTaskId(Long taskId);

    long countByTaskId(Long taskId);
}
