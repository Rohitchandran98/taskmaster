package com.airtribe.taskmaster.team;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamInvitationRepository extends JpaRepository<TeamInvitation, Long> {

    boolean existsByTeamIdAndEmailAndStatus(Long teamId, String email, InvitationStatus status);

    @EntityGraph(attributePaths = {"team", "invitedBy"})
    List<TeamInvitation> findByEmailAndStatusOrderByCreatedAtDesc(String email, InvitationStatus status);

    @EntityGraph(attributePaths = {"team", "invitedBy"})
    List<TeamInvitation> findByTeamIdOrderByCreatedAtDesc(Long teamId);
}
