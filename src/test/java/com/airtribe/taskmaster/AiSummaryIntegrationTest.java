package com.airtribe.taskmaster;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AiSummaryIntegrationTest extends IntegrationTest {

    @Test
    void summaryUsesRuleBasedGeneratorByDefault() throws Exception {
        TestUser u = newUser("Sum");
        long taskId = createTask(u, Map.of("title", "Prepare demo", "description", "Show the API. Then Q&A.",
                "priority", "HIGH")).get("id").asLong();
        mvc.perform(jsonAs(u, post("/api/v1/tasks/" + taskId + "/comments"), Map.of("body", "Slides are ready")))
                .andExpect(status().isCreated());

        mvc.perform(as(u, get("/api/v1/tasks/" + taskId + "/summary")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generator").value("rule-based"))
                .andExpect(jsonPath("$.summary", containsString("\"Prepare demo\" is open (high priority)")))
                .andExpect(jsonPath("$.summary", containsString("Slides are ready")));

        TestUser other = newUser("Other");
        mvc.perform(as(other, get("/api/v1/tasks/" + taskId + "/summary"))).andExpect(status().isNotFound());
    }

    @Test
    void descriptionDraft() throws Exception {
        TestUser u = newUser("Draft");
        mvc.perform(jsonAs(u, post("/api/v1/ai/description-draft"), Map.of("title", "Set up CI", "notes", "GitHub")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description", containsString("Goal: Set up CI.")))
                .andExpect(jsonPath("$.generator").value("rule-based"));
        mvc.perform(jsonAs(u, post("/api/v1/ai/description-draft"), Map.of("title", "")))
                .andExpect(status().isBadRequest());
    }
}
