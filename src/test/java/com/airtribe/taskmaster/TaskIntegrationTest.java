package com.airtribe.taskmaster;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TaskIntegrationTest extends IntegrationTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Test
    void crudLifecycleOfAPersonalTask() throws Exception {
        TestUser alice = newUser("Alice");
        JsonNode task = createTask(alice, Map.of("title", "  Write report ", "description", "Quarterly numbers",
                "dueDate", TODAY.plusDays(3).toString(), "priority", "HIGH"));
        long id = task.get("id").asLong();
        org.assertj.core.api.Assertions.assertThat(task.get("title").asText()).isEqualTo("Write report");
        org.assertj.core.api.Assertions.assertThat(task.get("status").asText()).isEqualTo("OPEN");

        mvc.perform(as(alice, get("/api/v1/tasks/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.creator.id").value(alice.id()))
                .andExpect(jsonPath("$.team").value(nullValue()))
                .andExpect(jsonPath("$.overdue").value(false));

        mvc.perform(jsonAs(alice, patch("/api/v1/tasks/" + id), Map.of("title", "Write Q3 report",
                        "status", "IN_PROGRESS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Write Q3 report"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.description").value("Quarterly numbers"));

        mvc.perform(as(alice, post("/api/v1/tasks/" + id + "/complete")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").value(notNullValue()));

        mvc.perform(jsonAs(alice, patch("/api/v1/tasks/" + id), Map.of("status", "OPEN")))
                .andExpect(jsonPath("$.completedAt").value(nullValue()));

        mvc.perform(as(alice, delete("/api/v1/tasks/" + id))).andExpect(status().isNoContent());
        mvc.perform(as(alice, get("/api/v1/tasks/" + id))).andExpect(status().isNotFound());
    }

    @Test
    void createValidatesInput() throws Exception {
        TestUser alice = newUser("Alice");
        mvc.perform(jsonAs(alice, post("/api/v1/tasks"), Map.of("title", "", "dueDate", TODAY.minusDays(1).toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("title", "dueDate")));
        mvc.perform(jsonAs(alice, post("/api/v1/tasks"), Map.of("title", "x", "priority", "SUPER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void outsidersCannotSeePersonalOrTeamTasks() throws Exception {
        TestUser alice = newUser("Alice");
        TestUser mallory = newUser("Mallory");
        JsonNode team = createTeam(alice, "Secret project");
        long personal = createTask(alice, Map.of("title", "Personal")).get("id").asLong();
        long teamTask = createTask(alice, Map.of("title", "Team", "teamId", team.get("id").asLong()))
                .get("id").asLong();

        for (long id : new long[]{personal, teamTask}) {
            mvc.perform(as(mallory, get("/api/v1/tasks/" + id))).andExpect(status().isNotFound());
            mvc.perform(jsonAs(mallory, patch("/api/v1/tasks/" + id), Map.of("title", "pwned")))
                    .andExpect(status().isNotFound());
            mvc.perform(as(mallory, delete("/api/v1/tasks/" + id))).andExpect(status().isNotFound());
        }
        mvc.perform(as(mallory, get("/api/v1/tasks"))).andExpect(jsonPath("$.totalElements").value(0));
        // and cannot create tasks in a team they don't belong to
        mvc.perform(jsonAs(mallory, post("/api/v1/tasks"), Map.of("title", "x", "teamId", team.get("id").asLong())))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyCreatorAssigneeOrTeamOwnerCanModify() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser creator = newUser("Creator");
        TestUser assignee = newUser("Assignee");
        TestUser bystander = newUser("Bystander");
        JsonNode team = createTeam(owner, "Platform");
        join(creator, team);
        join(assignee, team);
        join(bystander, team);
        long id = createTask(creator, Map.of("title", "Migrate DB", "teamId", team.get("id").asLong(),
                "assigneeId", assignee.id())).get("id").asLong();

        // every member can read it
        mvc.perform(as(bystander, get("/api/v1/tasks/" + id))).andExpect(status().isOk());
        // ... but a plain member can't change it
        mvc.perform(jsonAs(bystander, patch("/api/v1/tasks/" + id), Map.of("title", "nope")))
                .andExpect(status().isForbidden());
        mvc.perform(as(bystander, post("/api/v1/tasks/" + id + "/complete"))).andExpect(status().isForbidden());
        mvc.perform(as(bystander, delete("/api/v1/tasks/" + id))).andExpect(status().isForbidden());

        mvc.perform(jsonAs(assignee, patch("/api/v1/tasks/" + id), Map.of("status", "IN_PROGRESS")))
                .andExpect(status().isOk());
        mvc.perform(jsonAs(owner, patch("/api/v1/tasks/" + id), Map.of("priority", "URGENT")))
                .andExpect(status().isOk());
        // the assignee may modify but not delete
        mvc.perform(as(assignee, delete("/api/v1/tasks/" + id))).andExpect(status().isForbidden());
        mvc.perform(as(owner, delete("/api/v1/tasks/" + id))).andExpect(status().isNoContent());
    }

    @Test
    void assignmentRulesAndAssignedToMe() throws Exception {
        TestUser lead = newUser("Lead");
        TestUser dev = newUser("Dev");
        TestUser outsider = newUser("Outsider");
        JsonNode team = createTeam(lead, "Core");
        join(dev, team);
        long teamId = team.get("id").asLong();
        long id = createTask(lead, Map.of("title", "Fix login bug", "teamId", teamId)).get("id").asLong();

        mvc.perform(jsonAs(lead, put("/api/v1/tasks/" + id + "/assignee"), Map.of("assigneeId", outsider.id())))
                .andExpect(status().isBadRequest());
        mvc.perform(jsonAs(lead, put("/api/v1/tasks/" + id + "/assignee"), Map.of("assigneeId", dev.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignee.id").value(dev.id()));

        mvc.perform(as(dev, get("/api/v1/tasks/assigned-to-me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains((int) id)));
        mvc.perform(as(dev, get("/api/v1/tasks/assigned-to-me").param("status", "COMPLETED")))
                .andExpect(jsonPath("$.totalElements").value(0));

        Map<String, Object> unassign = new HashMap<>();
        unassign.put("assigneeId", null);
        mvc.perform(jsonAs(lead, put("/api/v1/tasks/" + id + "/assignee"), unassign))
                .andExpect(jsonPath("$.assignee").value(nullValue()));

        // personal tasks can't be handed to someone else
        long personal = createTask(lead, Map.of("title", "Mine")).get("id").asLong();
        mvc.perform(jsonAs(lead, put("/api/v1/tasks/" + personal + "/assignee"), Map.of("assigneeId", dev.id())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void filterSortSearchAndPaginate() throws Exception {
        TestUser u = newUser("Filter");
        JsonNode team = createTeam(u, "Filters");
        long teamId = team.get("id").asLong();
        createTask(u, Map.of("title", "Alpha deploy", "priority", "LOW", "dueDate", TODAY.plusDays(1).toString(),
                "teamId", teamId));
        createTask(u, Map.of("title", "Bravo", "description", "prepare the DEPLOY checklist", "priority", "URGENT",
                "dueDate", TODAY.plusDays(5).toString()));
        long charlie = createTask(u, Map.of("title", "Charlie", "priority", "MEDIUM",
                "dueDate", TODAY.plusDays(10).toString(), "assigneeId", u.id())).get("id").asLong();
        createTask(u, Map.of("title", "100% done_ish", "priority", "HIGH"));
        mvc.perform(as(u, post("/api/v1/tasks/" + charlie + "/complete"))).andExpect(status().isOk());

        // status filter
        mvc.perform(as(u, get("/api/v1/tasks").param("status", "COMPLETED")))
                .andExpect(jsonPath("$.content[*].title", contains("Charlie")));
        // text search in title OR description, case-insensitive
        mvc.perform(as(u, get("/api/v1/tasks").param("q", "deploy").param("sort", "title,asc")))
                .andExpect(jsonPath("$.content[*].title", contains("Alpha deploy", "Bravo")));
        // LIKE wildcards in the query are literals
        mvc.perform(as(u, get("/api/v1/tasks").param("q", "100%")))
                .andExpect(jsonPath("$.content[*].title", contains("100% done_ish")));
        mvc.perform(as(u, get("/api/v1/tasks").param("q", "_")))
                .andExpect(jsonPath("$.content[*].title", contains("100% done_ish")));
        // team + assignee filters
        mvc.perform(as(u, get("/api/v1/tasks").param("teamId", String.valueOf(teamId))))
                .andExpect(jsonPath("$.content[*].title", contains("Alpha deploy")));
        mvc.perform(as(u, get("/api/v1/tasks").param("assigneeId", String.valueOf(u.id()))))
                .andExpect(jsonPath("$.content[*].title", contains("Charlie")));
        // due date range (inclusive)
        mvc.perform(as(u, get("/api/v1/tasks").param("dueFrom", TODAY.plusDays(1).toString())
                        .param("dueTo", TODAY.plusDays(5).toString()).param("sort", "dueDate,asc")))
                .andExpect(jsonPath("$.content[*].title", contains("Alpha deploy", "Bravo")));
        // priority sorts by rank, not alphabetically
        mvc.perform(as(u, get("/api/v1/tasks").param("sort", "priority,desc")))
                .andExpect(jsonPath("$.content[*].priority", contains("URGENT", "HIGH", "MEDIUM", "LOW")));
        // pagination
        mvc.perform(as(u, get("/api/v1/tasks").param("size", "3").param("page", "1").param("sort", "title,asc")))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void invalidListParametersAreRejected() throws Exception {
        TestUser u = newUser("Params");
        mvc.perform(as(u, get("/api/v1/tasks").param("sort", "passwordHash,asc")))
                .andExpect(status().isBadRequest());
        mvc.perform(as(u, get("/api/v1/tasks").param("status", "DONE")))
                .andExpect(status().isBadRequest());
        mvc.perform(as(u, get("/api/v1/tasks").param("dueFrom", "2030-01-10").param("dueTo", "2030-01-01")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createReturnsLocationHeaderAndUnknownTaskIs404() throws Exception {
        TestUser u = newUser("Loc");
        mvc.perform(jsonAs(u, post("/api/v1/tasks"), Map.of("title", "Located")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/tasks/")));
        mvc.perform(as(u, get("/api/v1/tasks/999999")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"));
    }
}
