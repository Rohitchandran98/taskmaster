package com.airtribe.taskmaster.team;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TeamMembershipRepository extends JpaRepository<TeamMembership, Long> {

    @EntityGraph(attributePaths = {"team", "team.owner"})
    Optional<TeamMembership> findByTeamIdAndUserId(Long teamId, Long userId);

    boolean existsByTeamIdAndUserId(Long teamId, Long userId);

    @EntityGraph(attributePaths = {"team", "team.owner"})
    List<TeamMembership> findByUserIdOrderByJoinedAtAsc(Long userId);

    @EntityGraph(attributePaths = "user")
    List<TeamMembership> findByTeamIdOrderByJoinedAtAsc(Long teamId);

    @Query("select m.team.id as teamId, count(m) as members from TeamMembership m "
            + "where m.team.id in :teamIds group by m.team.id")
    List<MemberCount> countMembers(Collection<Long> teamIds);

    interface MemberCount {
        Long getTeamId();

        long getMembers();
    }
}
