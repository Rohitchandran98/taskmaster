package com.airtribe.taskmaster.comment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = "author")
    Page<Comment> findByTaskId(Long taskId, Pageable pageable);

    @EntityGraph(attributePaths = "author")
    List<Comment> findTop5ByTaskIdOrderByCreatedAtDesc(Long taskId);

    long countByTaskId(Long taskId);

    @EntityGraph(attributePaths = "author")
    Optional<Comment> findByIdAndTaskId(Long id, Long taskId);
}
