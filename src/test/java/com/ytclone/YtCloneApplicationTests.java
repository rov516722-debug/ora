package com.ytclone;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class YtCloneApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullYoutubeFlowWorksEndToEnd() throws Exception {
        // 1. Seeded videos are publicly readable
        MvcResult listRes = mockMvc.perform(get("/api/videos"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode videos = objectMapper.readTree(listRes.getResponse().getContentAsString());
        assertThat(videos.isArray()).isTrue();
        assertThat(videos.size()).isGreaterThanOrEqualTo(6);

        // 2. Register a new user
        String registerBody = """
                {
                  "username": "testcreator",
                  "email": "testcreator@example.com",
                  "password": "password123",
                  "displayName": "Test Creator"
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("testcreator"))
                .andReturn();
        String token = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        // 3. Upload a video file (stored as Oracle External LOB / BFILE)
        MockMultipartFile videoFile = new MockMultipartFile(
                "videoFile", "sample.mp4", "video/mp4", "fake-mp4-bytes-for-test".getBytes()
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/videos")
                        .file(videoFile)
                        .param("title", "My Oracle Spring Boot Demo")
                        .param("description", "Testing upload & streaming")
                        .param("category", "Programming")
                        .param("durationSeconds", "42")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("My Oracle Spring Boot Demo"))
                .andExpect(jsonPath("$.storageType").value("ORACLE_BFILE"))
                .andExpect(jsonPath("$.lobDirectory").value("YT_VIDEOS_DIR"))
                .andReturn();
        long videoId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // 3b. Inspect Oracle External LOB (BFILE) metadata
        mockMvc.perform(get("/api/videos/" + videoId + "/lob-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageType").value("ORACLE_BFILE"))
                .andExpect(jsonPath("$.directoryAlias").value("YT_VIDEOS_DIR"))
                .andExpect(jsonPath("$.fileExists").value(true))
                .andExpect(jsonPath("$.fileSizeBytes").value("fake-mp4-bytes-for-test".length()));

        // 4. Stream uploaded video with HTTP Range header
        mockMvc.perform(get("/api/videos/" + videoId + "/stream")
                        .header("Range", "bytes=0-9"))
                .andExpect(status().isPartialContent());

        // 5. Like video & add comment
        mockMvc.perform(post("/api/videos/" + videoId + "/react")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"LIKE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likesCount").value(1))
                .andExpect(jsonPath("$.userReaction").value("LIKE"));

        mockMvc.perform(post("/api/videos/" + videoId + "/comments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Great tutorial!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("Great tutorial!"));

        // 6. Fetch video detail (records view & watch history)
        mockMvc.perform(get("/api/videos/" + videoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewsCount").value(1))
                .andExpect(jsonPath("$.commentCount").value(1));

        // 7. Verify watch history & liked videos
        mockMvc.perform(get("/api/history").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(videoId));

        mockMvc.perform(get("/api/liked").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(videoId));

        // 8. Upload video by YouTube URL (no file) and auto-populate YouTube thumbnail
        mockMvc.perform(multipart("/api/videos")
                        .param("title", "YouTube URL Upload Test")
                        .param("category", "Music")
                        .param("externalVideoUrl", "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.streamUrl").value("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
                .andExpect(jsonPath("$.thumbnailUrl").value("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg"));

        // 9. Edit own video
        mockMvc.perform(put("/api/videos/" + videoId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated Oracle Demo\",\"description\":\"Edited desc\",\"category\":\"Science\",\"durationSeconds\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Oracle Demo"))
                .andExpect(jsonPath("$.category").value("Science"));

        // 10. Delete own video (with existing likes, comments, and watch history)
        mockMvc.perform(delete("/api/videos/" + videoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos/" + videoId))
                .andExpect(status().isNotFound());
    }
}
