package com.airtribe.taskmaster.team;

import com.airtribe.taskmaster.security.AuthUser;
import com.airtribe.taskmaster.team.TeamDtos.InvitationResponse;
import com.airtribe.taskmaster.team.TeamDtos.TeamResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Invitations for the logged-in user: list, accept, decline. */
@RestController
@RequestMapping("/api/v1/invitations")
@Tag(name = "Invitations", description = "Invitations addressed to the authenticated user's email")
public class InvitationController {

    private final TeamService teamService;

    public InvitationController(TeamService teamService) {
        this.teamService = teamService;
    }

    @GetMapping
    @Operation(summary = "List my pending invitations")
    public List<InvitationResponse> mine(@AuthenticationPrincipal AuthUser me) {
        return teamService.myPendingInvitations(me.id());
    }

    @PostMapping("/{invitationId}/accept")
    @Operation(summary = "Accept an invitation and join the team")
    public TeamResponse accept(@AuthenticationPrincipal AuthUser me, @PathVariable Long invitationId) {
        return teamService.acceptInvitation(invitationId, me.id());
    }

    @PostMapping("/{invitationId}/decline")
    @Operation(summary = "Decline an invitation")
    public InvitationResponse decline(@AuthenticationPrincipal AuthUser me, @PathVariable Long invitationId) {
        return teamService.declineInvitation(invitationId, me.id());
    }
}
