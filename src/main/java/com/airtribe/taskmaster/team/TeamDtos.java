package com.airtribe.taskmaster.team;

import com.airtribe.taskmaster.user.UserDtos.UserSummary;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class TeamDtos {

    private TeamDtos() {
    }

    public record CreateTeamRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description) {
    }

    public record InviteRequest(@NotBlank @Email @Size(max = 255) String email) {
    }

    public record JoinTeamRequest(@NotBlank @Size(max = 32) String joinCode) {
    }

    public record TeamResponse(Long id, String name, String description, UserSummary owner, TeamRole myRole,
                               long memberCount, String joinCode, Instant createdAt) {
    }

    public record MemberResponse(UserSummary user, TeamRole role, Instant joinedAt) {
        static MemberResponse from(TeamMembership m) {
            return new MemberResponse(UserSummary.from(m.getUser()), m.getRole(), m.getJoinedAt());
        }
    }

    public record InvitationResponse(Long id, Long teamId, String teamName, String email, UserSummary invitedBy,
                                     InvitationStatus status, Instant createdAt, Instant respondedAt) {
        static InvitationResponse from(TeamInvitation i) {
            return new InvitationResponse(i.getId(), i.getTeam().getId(), i.getTeam().getName(), i.getEmail(),
                    UserSummary.from(i.getInvitedBy()), i.getStatus(), i.getCreatedAt(), i.getRespondedAt());
        }
    }
}
