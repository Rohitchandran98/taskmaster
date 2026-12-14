package com.airtribe.taskmaster;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import java.util.Map;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class AuthIntegrationTest extends IntegrationTest {

    @Test
    void registerLoginAndReadProfile() throws Exception {
        TestUser alice = newUser("Alice");
        mvc.perform(as(alice, get("/api/v1/users/me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(alice.email()))
                .andExpect(jsonPath("$.fullName").value("Alice"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerNormalisesEmailAndRejectsDuplicates() throws Exception {
        String email = uniqueEmail("dup");
        var body = Map.of("email", email.toUpperCase(), "password", "Passw0rd!", "fullName", "Dup");
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(toJson(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", email, "password", "Passw0rd!", "fullName", "Dup"))))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void registerValidatesInputAsProblemDetail() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", "not-an-email", "password", "short", "fullName", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors[*].field",
                        Matchers.containsInAnyOrder("email", "password", "password", "fullName")));
    }

    @Test
    void malformedJsonIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void loginWithWrongPasswordOrUnknownEmailIs401() throws Exception {
        TestUser bob = newUser("Bob");
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", bob.email(), "password", "WrongPass1"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", uniqueEmail("ghost"), "password", "WrongPass1"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid or expired token"));
    }

    @Test
    void logoutRevokesTheTokenButNotOtherSessions() throws Exception {
        TestUser carol = newUser("Carol");
        String secondToken = body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(toJson(Map.of("email", carol.email(), "password", "Passw0rd!")))).andReturn())
                .get("accessToken").asText();

        mvc.perform(as(carol, post("/api/v1/auth/logout"))).andExpect(status().isNoContent());

        mvc.perform(as(carol, get("/api/v1/users/me")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Token has been revoked (logged out)"));
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isOk());
    }

    @Test
    void logoutWithoutTokenIs401() throws Exception {
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void updateProfileAndChangePassword() throws Exception {
        TestUser dave = newUser("Dave");
        mvc.perform(jsonAs(dave, patch("/api/v1/users/me"), Map.of("fullName", "David", "bio", "Backend dev")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("David"))
                .andExpect(jsonPath("$.bio").value("Backend dev"))
                .andExpect(jsonPath("$.email").value(dave.email()));
        mvc.perform(jsonAs(dave, patch("/api/v1/users/me"), Map.of("fullName", "   ")))
                .andExpect(status().isBadRequest());

        mvc.perform(jsonAs(dave, put("/api/v1/users/me/password"),
                        Map.of("currentPassword", "nope-wrong1", "newPassword", "NewPassw0rd")))
                .andExpect(status().isBadRequest());
        mvc.perform(jsonAs(dave, put("/api/v1/users/me/password"),
                        Map.of("currentPassword", "Passw0rd!", "newPassword", "NewPassw0rd")))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", dave.email(), "password", "NewPassw0rd"))))
                .andExpect(status().isOk());
    }

    @Test
    void openApiDocsArePublic() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("TaskMaster API"));
    }
}
