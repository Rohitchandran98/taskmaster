package com.airtribe.taskmaster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.notification.NotificationService;
import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

class NotificationIntegrationTest extends IntegrationTest {

    @Autowired
    NotificationService notifications;

    @Test
    void streamRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream")).andExpect(status().isUnauthorized());
    }

    @Test
    void assigneeReceivesAnEventOnTheirStream() throws Exception {
        TestUser lead = newUser("Lead");
        TestUser dev = newUser("Dev");
        JsonNode team = createTeam(lead, "Realtime");
        join(dev, team);
        long taskId = createTask(lead, Map.of("title", "Ship SSE", "teamId", team.get("id").asLong()))
                .get("id").asLong();

        // EventSource-style auth via query parameter (only allowed on this endpoint)
        MvcResult stream = mvc.perform(get("/api/v1/notifications/stream").param("access_token", dev.token()))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(notifications.connectionCount(dev.id())).isEqualTo(1);

        mvc.perform(jsonAs(lead, put("/api/v1/tasks/" + taskId + "/assignee"), Map.of("assigneeId", dev.id())))
                .andExpect(status().isOk());

        String events = stream.getResponse().getContentAsString();
        assertThat(events).contains("event:connected");
        assertThat(events).contains("event:TASK_ASSIGNED");
        assertThat(events).contains("Lead assigned you \\\"Ship SSE\\\"");
    }

    @Test
    void accessTokenQueryParamIsIgnoredElsewhere() throws Exception {
        TestUser u = newUser("U");
        mvc.perform(get("/api/v1/users/me").param("access_token", u.token())).andExpect(status().isUnauthorized());
    }
}
