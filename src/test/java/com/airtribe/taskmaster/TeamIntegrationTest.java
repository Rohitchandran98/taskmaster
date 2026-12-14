package com.airtribe.taskmaster;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TeamIntegrationTest extends IntegrationTest {

    @Test
    void createTeamMakesCallerOwner() throws Exception {
        TestUser owner = newUser("Owner");
        JsonNode team = createTeam(owner, "Apollo");
        long id = team.get("id").asLong();
        org.assertj.core.api.Assertions.assertThat(team.get("myRole").asText()).isEqualTo("OWNER");
        org.assertj.core.api.Assertions.assertThat(team.get("joinCode").asText()).hasSize(10);

        mvc.perform(as(owner, get("/api/v1/teams")))
                .andExpect(jsonPath("$[*].id", contains((int) id)))
                .andExpect(jsonPath("$[0].memberCount").value(1));
        mvc.perform(as(owner, get("/api/v1/teams/" + id + "/members")))
                .andExpect(jsonPath("$[0].user.id").value(owner.id()))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    @Test
    void nonMembersCannotSeeTheTeam() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser stranger = newUser("Stranger");
        long id = createTeam(owner, "Hidden").get("id").asLong();
        mvc.perform(as(stranger, get("/api/v1/teams/" + id))).andExpect(status().isNotFound());
        mvc.perform(as(stranger, get("/api/v1/teams/" + id + "/members"))).andExpect(status().isNotFound());
        mvc.perform(jsonAs(stranger, post("/api/v1/teams/" + id + "/invitations"), Map.of("email", "x@example.com")))
                .andExpect(status().isNotFound());
    }

    @Test
    void inviteAcceptFlow() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser invitee = newUser("Invitee");
        long teamId = createTeam(owner, "Gemini").get("id").asLong();

        JsonNode inv = body(mvc.perform(jsonAs(owner, post("/api/v1/teams/" + teamId + "/invitations"),
                        Map.of("email", invitee.email().toUpperCase())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.email").value(invitee.email()))
                .andReturn());
        long invId = inv.get("id").asLong();

        // duplicate pending invitation
        mvc.perform(jsonAs(owner, post("/api/v1/teams/" + teamId + "/invitations"), Map.of("email", invitee.email())))
                .andExpect(status().isConflict());
        // owner sees it; invitee sees it in their inbox
        mvc.perform(as(owner, get("/api/v1/teams/" + teamId + "/invitations"))).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(as(invitee, get("/api/v1/invitations")))
                .andExpect(jsonPath("$[*].id", contains((int) invId)))
                .andExpect(jsonPath("$[0].teamName").value("Gemini"));
        // nobody else can answer it
        mvc.perform(as(owner, post("/api/v1/invitations/" + invId + "/accept"))).andExpect(status().isNotFound());

        mvc.perform(as(invitee, post("/api/v1/invitations/" + invId + "/accept")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(teamId))
                .andExpect(jsonPath("$.myRole").value("MEMBER"))
                .andExpect(jsonPath("$.memberCount").value(2));
        // can't answer twice
        mvc.perform(as(invitee, post("/api/v1/invitations/" + invId + "/decline"))).andExpect(status().isConflict());
        mvc.perform(as(invitee, get("/api/v1/invitations"))).andExpect(jsonPath("$", hasSize(0)));
        // already a member now
        mvc.perform(jsonAs(owner, post("/api/v1/teams/" + teamId + "/invitations"), Map.of("email", invitee.email())))
                .andExpect(status().isConflict());
    }

    @Test
    void declineInvitation() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser invitee = newUser("Invitee");
        long teamId = createTeam(owner, "Mercury").get("id").asLong();
        long invId = body(mvc.perform(jsonAs(owner, post("/api/v1/teams/" + teamId + "/invitations"),
                Map.of("email", invitee.email()))).andReturn()).get("id").asLong();

        mvc.perform(as(invitee, post("/api/v1/invitations/" + invId + "/decline")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));
        mvc.perform(as(invitee, get("/api/v1/teams/" + teamId))).andExpect(status().isNotFound());
    }

    @Test
    void onlyOwnerCanInvite() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser member = newUser("Member");
        JsonNode team = createTeam(owner, "Vostok");
        join(member, team);
        mvc.perform(jsonAs(member, post("/api/v1/teams/" + team.get("id").asLong() + "/invitations"),
                        Map.of("email", uniqueEmail("friend"))))
                .andExpect(status().isForbidden());
        mvc.perform(jsonAs(owner, post("/api/v1/teams/" + team.get("id").asLong() + "/invitations"),
                        Map.of("email", "bad")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void joinByCodeAndMembership() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser joiner = newUser("Joiner");
        JsonNode team = createTeam(owner, "Soyuz");
        long teamId = team.get("id").asLong();

        mvc.perform(jsonAs(joiner, post("/api/v1/teams/join"), Map.of("joinCode", "NOPE")))
                .andExpect(status().isNotFound());
        mvc.perform(jsonAs(joiner, post("/api/v1/teams/join"),
                        Map.of("joinCode", team.get("joinCode").asText().toLowerCase())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("MEMBER"));
        mvc.perform(jsonAs(joiner, post("/api/v1/teams/join"), Map.of("joinCode", team.get("joinCode").asText())))
                .andExpect(status().isConflict());
        mvc.perform(as(owner, get("/api/v1/teams/" + teamId + "/members")))
                .andExpect(jsonPath("$[*].user.id", containsInAnyOrder(owner.id().intValue(), joiner.id().intValue())));
    }

    @Test
    void removingAMemberUnassignsTheirTasksAndRevokesAccess() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser member = newUser("Member");
        JsonNode team = createTeam(owner, "Luna");
        long teamId = team.get("id").asLong();
        join(member, team);
        long taskId = createTask(owner, Map.of("title", "Docs", "teamId", teamId, "assigneeId", member.id()))
                .get("id").asLong();

        // members can't remove others; owner can't leave
        mvc.perform(as(member, delete("/api/v1/teams/" + teamId + "/members/" + owner.id())))
                .andExpect(status().isForbidden());
        mvc.perform(as(owner, delete("/api/v1/teams/" + teamId + "/members/" + owner.id())))
                .andExpect(status().isBadRequest());

        mvc.perform(as(owner, delete("/api/v1/teams/" + teamId + "/members/" + member.id())))
                .andExpect(status().isNoContent());
        mvc.perform(as(member, get("/api/v1/tasks/" + taskId))).andExpect(status().isNotFound());
        mvc.perform(as(owner, get("/api/v1/tasks/" + taskId))).andExpect(jsonPath("$.assignee").value(nullValue()));
    }

    @Test
    void memberCanLeave() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser member = newUser("Member");
        JsonNode team = createTeam(owner, "Vega");
        join(member, team);
        mvc.perform(as(member, delete("/api/v1/teams/" + team.get("id").asLong() + "/members/" + member.id())))
                .andExpect(status().isNoContent());
        mvc.perform(as(member, get("/api/v1/teams"))).andExpect(jsonPath("$", hasSize(0)));
    }
}
