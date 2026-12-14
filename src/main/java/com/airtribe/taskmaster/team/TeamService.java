package com.airtribe.taskmaster.team;

import com.airtribe.taskmaster.common.BadRequestException;
import com.airtribe.taskmaster.common.ConflictException;
import com.airtribe.taskmaster.common.ForbiddenException;
import com.airtribe.taskmaster.common.NotFoundException;
import com.airtribe.taskmaster.task.TaskRepository;
import com.airtribe.taskmaster.team.TeamDtos.CreateTeamRequest;
import com.airtribe.taskmaster.team.TeamDtos.InvitationResponse;
import com.airtribe.taskmaster.team.TeamDtos.MemberResponse;
import com.airtribe.taskmaster.team.TeamDtos.TeamResponse;
import com.airtribe.taskmaster.user.AuthService;
import com.airtribe.taskmaster.user.User;
import com.airtribe.taskmaster.user.UserDtos.UserSummary;
import com.airtribe.taskmaster.user.UserService;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Teams, members and invitations. Non-members get 404, owner-only actions give 403. */
@Service
public class TeamService {

    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TeamRepository teams;
    private final TeamMembershipRepository memberships;
    private final TeamInvitationRepository invitations;
    private final TaskRepository tasks;
    private final UserService userService;

    public TeamService(TeamRepository teams, TeamMembershipRepository memberships,
                       TeamInvitationRepository invitations, TaskRepository tasks, UserService userService) {
        this.teams = teams;
        this.memberships = memberships;
        this.invitations = invitations;
        this.tasks = tasks;
        this.userService = userService;
    }

    // caller's membership, or 404
    @Transactional(readOnly = true)
    public TeamMembership requireMembership(Long teamId, Long userId) {
        return memberships.findByTeamIdAndUserId(teamId, userId)
                .orElseThrow(() -> new NotFoundException("Team " + teamId + " not found"));
    }

    @Transactional(readOnly = true)
    public boolean isMember(Long teamId, Long userId) {
        return memberships.existsByTeamIdAndUserId(teamId, userId);
    }

    private TeamMembership requireOwner(Long teamId, Long userId) {
        TeamMembership m = requireMembership(teamId, userId);
        if (m.getRole() != TeamRole.OWNER) {
            throw new ForbiddenException("Only the team owner can do this");
        }
        return m;
    }

    @Transactional
    public TeamResponse create(Long userId, CreateTeamRequest req) {
        User owner = userService.require(userId);
        String description = req.description() == null || req.description().isBlank() ? null : req.description().trim();
        Team team = teams.save(new Team(req.name().trim(), description, owner, newJoinCode()));
        memberships.save(new TeamMembership(team, owner, TeamRole.OWNER));
        return toResponse(team, TeamRole.OWNER, 1);
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> listMine(Long userId) {
        List<TeamMembership> mine = memberships.findByUserIdOrderByJoinedAtAsc(userId);
        if (mine.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = memberships.countMembers(mine.stream().map(m -> m.getTeam().getId()).toList())
                .stream().collect(Collectors.toMap(TeamMembershipRepository.MemberCount::getTeamId,
                        TeamMembershipRepository.MemberCount::getMembers));
        return mine.stream()
                .map(m -> toResponse(m.getTeam(), m.getRole(), counts.getOrDefault(m.getTeam().getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TeamResponse get(Long teamId, Long userId) {
        TeamMembership m = requireMembership(teamId, userId);
        long count = memberships.countMembers(List.of(teamId)).stream().findFirst()
                .map(TeamMembershipRepository.MemberCount::getMembers).orElse(0L);
        return toResponse(m.getTeam(), m.getRole(), count);
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> members(Long teamId, Long userId) {
        requireMembership(teamId, userId);
        return memberships.findByTeamIdOrderByJoinedAtAsc(teamId).stream().map(MemberResponse::from).toList();
    }

    @Transactional
    public InvitationResponse invite(Long teamId, Long userId, String rawEmail) {
        TeamMembership owner = requireOwner(teamId, userId);
        String email = AuthService.normaliseEmail(rawEmail);
        boolean alreadyMember = memberships.findByTeamIdOrderByJoinedAtAsc(teamId).stream()
                .anyMatch(m -> m.getUser().getEmail().equals(email));
        if (alreadyMember) {
            throw new ConflictException(email + " is already a member of this team");
        }
        if (invitations.existsByTeamIdAndEmailAndStatus(teamId, email, InvitationStatus.PENDING)) {
            throw new ConflictException("A pending invitation for " + email + " already exists");
        }
        TeamInvitation inv = invitations.save(new TeamInvitation(owner.getTeam(), email, owner.getUser()));
        return InvitationResponse.from(inv);
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> teamInvitations(Long teamId, Long userId) {
        requireOwner(teamId, userId);
        return invitations.findByTeamIdOrderByCreatedAtDesc(teamId).stream().map(InvitationResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> myPendingInvitations(Long userId) {
        User me = userService.require(userId);
        return invitations.findByEmailAndStatusOrderByCreatedAtDesc(me.getEmail(), InvitationStatus.PENDING)
                .stream().map(InvitationResponse::from).toList();
    }

    @Transactional
    public TeamResponse acceptInvitation(Long invitationId, Long userId) {
        User me = userService.require(userId);
        TeamInvitation inv = requirePendingInvitationFor(invitationId, me);
        inv.respond(InvitationStatus.ACCEPTED);
        Team team = inv.getTeam();
        if (!memberships.existsByTeamIdAndUserId(team.getId(), userId)) {
            memberships.save(new TeamMembership(team, me, TeamRole.MEMBER));
        }
        return get(team.getId(), userId);
    }

    @Transactional
    public InvitationResponse declineInvitation(Long invitationId, Long userId) {
        User me = userService.require(userId);
        TeamInvitation inv = requirePendingInvitationFor(invitationId, me);
        inv.respond(InvitationStatus.DECLINED);
        return InvitationResponse.from(inv);
    }

    private TeamInvitation requirePendingInvitationFor(Long invitationId, User me) {
        TeamInvitation inv = invitations.findById(invitationId)
                .filter(i -> i.getEmail().equals(me.getEmail()))
                .orElseThrow(() -> new NotFoundException("Invitation " + invitationId + " not found"));
        if (inv.getStatus() != InvitationStatus.PENDING) {
            throw new ConflictException("Invitation has already been " + inv.getStatus().name().toLowerCase());
        }
        return inv;
    }

    @Transactional
    public TeamResponse join(Long userId, String joinCode) {
        Team team = teams.findByJoinCode(joinCode.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("No team matches this join code"));
        if (memberships.existsByTeamIdAndUserId(team.getId(), userId)) {
            throw new ConflictException("You are already a member of this team");
        }
        memberships.save(new TeamMembership(team, userService.require(userId), TeamRole.MEMBER));
        return get(team.getId(), userId);
    }

    // owner removes a member, or a member leaves. Their tasks in the team get unassigned.
    @Transactional
    public void removeMember(Long teamId, Long callerId, Long memberId) {
        TeamMembership caller = requireMembership(teamId, callerId);
        boolean self = callerId.equals(memberId);
        if (!self && caller.getRole() != TeamRole.OWNER) {
            throw new ForbiddenException("Only the team owner can remove other members");
        }
        TeamMembership target = memberships.findByTeamIdAndUserId(teamId, memberId)
                .orElseThrow(() -> new NotFoundException("User " + memberId + " is not a member of this team"));
        if (target.getRole() == TeamRole.OWNER) {
            throw new BadRequestException("The team owner cannot leave or be removed");
        }
        tasks.clearAssigneeInTeam(teamId, memberId);
        memberships.delete(target);
    }

    private TeamResponse toResponse(Team team, TeamRole myRole, long memberCount) {
        return new TeamResponse(team.getId(), team.getName(), team.getDescription(),
                UserSummary.from(team.getOwner()), myRole, memberCount, team.getJoinCode(), team.getCreatedAt());
    }

    static String newJoinCode() {
        char[] code = new char[10];
        for (int i = 0; i < code.length; i++) {
            code[i] = CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)];
        }
        return new String(code);
    }
}
