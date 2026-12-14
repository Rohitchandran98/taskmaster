package com.airtribe.taskmaster.task;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TaskRepository extends JpaRepository<Task, Long>, JpaSpecificationExecutor<Task> {

    // load creator, assignee and team in the same query (avoids N+1)
    @Override
    @EntityGraph(attributePaths = {"creator", "assignee", "team", "team.owner"})
    Page<Task> findAll(Specification<Task> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"creator", "assignee", "team", "team.owner"})
    Optional<Task> findWithRefsById(Long id);

    @Modifying
    @Query("update Task t set t.assignee = null where t.team.id = :teamId and t.assignee.id = :userId")
    int clearAssigneeInTeam(Long teamId, Long userId);
}
