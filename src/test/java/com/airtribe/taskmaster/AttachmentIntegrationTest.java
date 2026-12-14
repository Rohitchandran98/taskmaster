package com.airtribe.taskmaster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.airtribe.taskmaster.support.IntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class AttachmentIntegrationTest extends IntegrationTest {

    private static final Path STORAGE = Path.of("target/test-attachments");

    @Test
    void uploadListDownloadDelete() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser member = newUser("Member");
        TestUser outsider = newUser("Outsider");
        JsonNode team = createTeam(owner, "Files");
        join(member, team);
        long taskId = createTask(owner, Map.of("title", "Design", "teamId", team.get("id").asLong()))
                .get("id").asLong();
        String base = "/api/v1/tasks/" + taskId + "/attachments";
        byte[] bytes = "hello, attachment".getBytes(StandardCharsets.UTF_8);
        var file = new MockMultipartFile("file", "../../etc/notes.txt", "text/plain", bytes);

        JsonNode uploaded = body(mvc.perform(as(member, multipart(base).file(file)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filename").value("notes.txt"))
                .andExpect(jsonPath("$.sizeBytes").value(bytes.length))
                .andExpect(jsonPath("$.uploadedBy.id").value(member.id()))
                .andReturn());
        long id = uploaded.get("id").asLong();
        long filesOnDisk = countFiles();

        mvc.perform(as(owner, get(base))).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(as(owner, get(uploaded.get("downloadUrl").asText())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment; filename=")))
                .andExpect(content().contentType("text/plain"))
                .andExpect(content().bytes(bytes));

        mvc.perform(as(outsider, get(base))).andExpect(status().isNotFound());
        mvc.perform(as(outsider, get(base + "/" + id + "/download"))).andExpect(status().isNotFound());
        mvc.perform(as(outsider, multipart(base).file(file))).andExpect(status().isNotFound());

        // another plain member can't delete someone else's file; the uploader can
        TestUser other = newUser("Other");
        join(other, team);
        mvc.perform(as(other, delete(base + "/" + id))).andExpect(status().isForbidden());
        mvc.perform(as(member, delete(base + "/" + id))).andExpect(status().isNoContent());
        mvc.perform(as(owner, get(base))).andExpect(jsonPath("$", hasSize(0)));
        assertThat(countFiles()).isEqualTo(filesOnDisk - 1);
    }

    @Test
    void emptyOrMissingFileIsRejected() throws Exception {
        TestUser u = newUser("U");
        long taskId = createTask(u, Map.of("title", "x")).get("id").asLong();
        String base = "/api/v1/tasks/" + taskId + "/attachments";
        mvc.perform(as(u, multipart(base).file(new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]))))
                .andExpect(status().isBadRequest());
        mvc.perform(as(u, multipart(base))).andExpect(status().isBadRequest());
    }

    @Test
    void deletingATaskRemovesItsFiles() throws Exception {
        TestUser u = newUser("U");
        long taskId = createTask(u, Map.of("title", "With file")).get("id").asLong();
        JsonNode a = body(mvc.perform(as(u, multipart("/api/v1/tasks/" + taskId + "/attachments")
                .file(new MockMultipartFile("file", "a.bin", "application/octet-stream", new byte[]{1, 2, 3}))))
                .andExpect(status().isCreated()).andReturn());
        long before = countFiles();
        mvc.perform(as(u, delete("/api/v1/tasks/" + taskId))).andExpect(status().isNoContent());
        assertThat(countFiles()).isEqualTo(before - 1);
        assertThat(a.get("id").asLong()).isPositive();
    }

    private static long countFiles() throws Exception {
        try (var s = Files.list(STORAGE)) {
            return s.count();
        }
    }
}
