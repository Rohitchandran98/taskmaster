package com.airtribe.taskmaster.team;

import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.team.TeamDtos.CreateTeamRequest;
import com.airtribe.taskmaster.team.TeamDtos.InvitationResponse;
import com.airtribe.taskmaster.team.TeamDtos.InviteRequest;
import com.airtribe.taskmaster.team.TeamDtos.JoinTeamRequest;
import com.airtribe.taskmaster.team.TeamDtos.MemberResponse;
import com.airtribe.taskmaster.team.TeamDtos.TeamResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teams")
@Tag(name = "Teams", description = "Teams/projects, members and invitations")
public class TeamController {

    private final TeamService teamService;

    public TeamController(TeamService teamService) {
        this.teamService = teamService;
    }

    @PostMapping
    @Operation(summary = "Create a team; the caller becomes its OWNER")
    public ResponseEntity<TeamResponse> create(@AuthenticationPrincipal AuthUser me,
                                               @Valid @RequestBody CreateTeamRequest request) {
        TeamResponse team = teamService.create(me.id(), request);
        return ResponseEntity.created(URI.create("/api/v1/teams/" + team.id())).body(team);
    }

    @GetMapping
    @Operation(summary = "List the teams I belong to")
    public List<TeamResponse> mine(@AuthenticationPrincipal AuthUser me) {
        return teamService.listMine(me.id());
    }

    @GetMapping("/{teamId}")
    @Operation(summary = "Get a team I belong to")
    public TeamResponse get(@AuthenticationPrincipal AuthUser me, @PathVariable Long teamId) {
        return teamService.get(teamId, me.id());
    }

    @GetMapping("/{teamId}/members")
    @Operation(summary = "List team members")
    public List<MemberResponse> members(@AuthenticationPrincipal AuthUser me, @PathVariable Long teamId) {
        return teamService.members(teamId, me.id());
    }

    @DeleteMapping("/{teamId}/members/{userId}")
    @Operation(summary = "Remove a member (owner) or leave the team (your own user id)")
    public ResponseEntity<Void> removeMember(@AuthenticationPrincipal AuthUser me, @PathVariable Long teamId,
                                             @PathVariable Long userId) {
        teamService.removeMember(teamId, me.id(), userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{teamId}/invitations")
    @Operation(summary = "Invite someone by email (owner only)")
    public ResponseEntity<InvitationResponse> invite(@AuthenticationPrincipal AuthUser me, @PathVariable Long teamId,
                                                     @Valid @RequestBody InviteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(teamService.invite(teamId, me.id(), request.email()));
    }

    @GetMapping("/{teamId}/invitations")
    @Operation(summary = "List all invitations sent for a team (owner only)")
    public List<InvitationResponse> invitations(@AuthenticationPrincipal AuthUser me, @PathVariable Long teamId) {
        return teamService.teamInvitations(teamId, me.id());
    }

    @PostMapping("/join")
    @Operation(summary = "Join a team using its join code")
    public TeamResponse join(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody JoinTeamRequest request) {
        return teamService.join(me.id(), request.joinCode());
    }
}
