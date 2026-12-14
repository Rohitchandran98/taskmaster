package com.airtribe.taskmaster.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// Base class for MockMvc tests. Tests share the DB, so each test registers its own users.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    public record TestUser(Long id, String email, String token) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    protected TestUser newUser(String name) throws Exception {
        String email = uniqueEmail(name.toLowerCase());
        String password = "Passw0rd!";
        JsonNode registered = body(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", email, "password", password, "fullName", name))))
                .andExpect(status().isCreated()).andReturn());
        JsonNode login = body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn());
        return new TestUser(registered.get("id").asLong(), email, login.get("accessToken").asText());
    }

    protected JsonNode createTeam(TestUser owner, String name) throws Exception {
        return body(mvc.perform(post("/api/v1/teams").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn());
    }

    protected void join(TestUser member, JsonNode team) throws Exception {
        mvc.perform(post("/api/v1/teams/join").header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("joinCode", team.get("joinCode").asText()))))
                .andExpect(status().isOk());
    }

    protected JsonNode createTask(TestUser user, Map<String, ?> body) throws Exception {
        return body(mvc.perform(post("/api/v1/tasks").header(HttpHeaders.AUTHORIZATION, user.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(body)))
                .andExpect(status().isCreated()).andReturn());
    }

    protected MockHttpServletRequestBuilder as(TestUser user, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, user.bearer());
    }

    protected MockHttpServletRequestBuilder jsonAs(TestUser user, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return as(user, request).contentType(MediaType.APPLICATION_JSON).content(toJson(body));
    }

    protected String toJson(Object value) throws Exception {
        return json.writeValueAsString(value);
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }
}
