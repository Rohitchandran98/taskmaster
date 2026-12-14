package com.airtribe.taskmaster;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// Runs Flyway and the task queries on a real (embedded) PostgreSQL, because the other tests use H2.
class PostgresCompatibilityTest extends IntegrationTest {

    static final EmbeddedPostgres POSTGRES = start();

    static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.builder().start();
        } catch (IOException e) {
            throw new IllegalStateException("Could not start embedded PostgreSQL", e);
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
    }

    @AfterAll
    static void stop() throws IOException {
        POSTGRES.close();
    }

    @Test
    void endToEndOnPostgres() throws Exception {
        TestUser owner = newUser("PgOwner");
        TestUser member = newUser("PgMember");
        JsonNode team = createTeam(owner, "Pg team");
        join(member, team);
        long teamId = team.get("id").asLong();
        createTask(owner, Map.of("title", "Tune 100% of queries", "priority", "URGENT", "teamId", teamId,
                "assigneeId", member.id()));
        createTask(owner, Map.of("title", "Personal", "description", "nothing about QUERIES here", "priority", "LOW"));

        mvc.perform(as(owner, get("/api/v1/tasks").param("q", "queries").param("sort", "priority,desc")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].priority", contains("URGENT", "LOW")));
        mvc.perform(as(owner, get("/api/v1/tasks").param("q", "100%")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(member, get("/api/v1/tasks")))
                .andExpect(jsonPath("$.content[*].title", contains("Tune 100% of queries")));
        mvc.perform(as(member, get("/api/v1/tasks/assigned-to-me")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(owner, get("/api/v1/teams"))).andExpect(jsonPath("$[0].memberCount").value(2));
        mvc.perform(as(owner, post("/api/v1/auth/logout"))).andExpect(status().isNoContent());
        mvc.perform(as(owner, get("/api/v1/users/me"))).andExpect(status().isUnauthorized());
    }
}
