package com.airtribe.taskmaster;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CommentIntegrationTest extends IntegrationTest {

    @Test
    void teamMembersDiscussATask() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser member = newUser("Member");
        TestUser outsider = newUser("Outsider");
        JsonNode team = createTeam(owner, "Comments");
        join(member, team);
        long taskId = createTask(owner, Map.of("title", "Plan sprint", "teamId", team.get("id").asLong()))
                .get("id").asLong();
        String base = "/api/v1/tasks/" + taskId + "/comments";

        long first = body(mvc.perform(jsonAs(owner, post(base), Map.of("body", "Kickoff on Monday")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.id").value(owner.id()))
                .andExpect(jsonPath("$.edited").value(false))
                .andReturn()).get("id").asLong();
        long second = body(mvc.perform(jsonAs(member, post(base), Map.of("body", "Works for me")))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();

        mvc.perform(as(member, get(base)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].body", contains("Kickoff on Monday", "Works for me")));

        // outsiders can neither read nor write
        mvc.perform(as(outsider, get(base))).andExpect(status().isNotFound());
        mvc.perform(jsonAs(outsider, post(base), Map.of("body", "hi"))).andExpect(status().isNotFound());

        // validation
        mvc.perform(jsonAs(member, post(base), Map.of("body", " "))).andExpect(status().isBadRequest());

        // only the author edits
        mvc.perform(jsonAs(owner, patch(base + "/" + second), Map.of("body", "hijack")))
                .andExpect(status().isForbidden());
        mvc.perform(jsonAs(member, patch(base + "/" + second), Map.of("body", "Works for me, see you then")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("Works for me, see you then"));

        // author or team owner deletes; other members can't
        mvc.perform(as(member, delete(base + "/" + first))).andExpect(status().isForbidden());
        mvc.perform(as(owner, delete(base + "/" + second))).andExpect(status().isNoContent());
        mvc.perform(as(owner, delete(base + "/" + first))).andExpect(status().isNoContent());
        mvc.perform(as(owner, get(base))).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void commentIdMustBelongToTheTask() throws Exception {
        TestUser u = newUser("U");
        long t1 = createTask(u, Map.of("title", "One")).get("id").asLong();
        long t2 = createTask(u, Map.of("title", "Two")).get("id").asLong();
        long c = body(mvc.perform(jsonAs(u, post("/api/v1/tasks/" + t1 + "/comments"), Map.of("body", "x")))
                .andReturn()).get("id").asLong();
        mvc.perform(as(u, delete("/api/v1/tasks/" + t2 + "/comments/" + c))).andExpect(status().isNotFound());
    }
}
