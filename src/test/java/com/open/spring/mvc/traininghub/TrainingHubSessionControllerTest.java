package com.open.spring.mvc.traininghub;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.ArgumentCaptor;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.open.spring.mvc.person.PersonJpaRepository;

class TrainingHubSessionControllerTest {

    private MockMvc mockMvc;

        private ObjectMapper objectMapper;

        private TrainingHubSessionController controller;

        @Mock
    private TrainingHubSessionRepository repo;

        @Mock
    private PersonJpaRepository personRepo;

        @BeforeEach
        void setUp() {
                MockitoAnnotations.openMocks(this);
                controller = new TrainingHubSessionController();
                objectMapper = new ObjectMapper();
                objectMapper.registerModule(new JavaTimeModule());
                objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

                ReflectionTestUtils.setField(controller, "repo", repo);
                ReflectionTestUtils.setField(controller, "personRepo", personRepo);
                ReflectionTestUtils.setField(controller, "objectMapper", objectMapper);

                mockMvc = MockMvcBuilders.standaloneSetup(controller)
                                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                                .build();
        }

    @Test
    @DisplayName("POST /sessions persists a run and overwrites incorrect client-derived values")
    void createSessionRecomputesDerivedFieldsServerSide() throws Exception {
        when(repo.save(any(TrainingHubSession.class))).thenAnswer(invocation -> {
            TrainingHubSession session = invocation.getArgument(0);
            session.setId(12L);
            return session;
        });

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("checkpoints", List.of("WelcomeZone", "ArtZone", "CopyZone", "FlowZone"));
        payload.put("completionRate", 1);
        payload.put("completed", true);
        payload.put("source", "training-hub-web");
        payload.put("classifier", classifierPayload(6, 5, 5, 999));

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("playerName", "Volunteer");
        requestBody.put("levelId", "training-hub-team-starter-map");
        requestBody.put("checkpointsVisited", 4);
        requestBody.put("checkpointsTotal", 5);
        requestBody.put("dialoguesCompleted", 4);
        requestBody.put("timePlayedSeconds", 142);
        requestBody.put("completionRate", 1);
        requestBody.put("completed", true);
        requestBody.put("score", 99);
        requestBody.put("checkpoints", List.of("WelcomeZone", "ArtZone", "CopyZone", "FlowZone"));
        requestBody.put("details", "{\"checkpoints\":[\"WelcomeZone\"],\"completionRate\":1,\"completed\":true,\"source\":\"training-hub-web\"}");
        requestBody.put("payload", payload);
        requestBody.put("createdAt", "2026-05-12T18:30:00.000Z");

        mockMvc.perform(post("/api/training-hub/sessions")
                .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.score").value(683))
                .andExpect(jsonPath("$.completionRate").value(80))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.classifierAttempts").value(5))
                .andExpect(jsonPath("$.classifierCorrect").value(5))
                .andExpect(jsonPath("$.classifierBonusScore").value(25))
                .andExpect(jsonPath("$.payload", containsString("\"bonusScore\":25")))
                .andExpect(jsonPath("$.details", containsString("\"bonusScore\":25")))
                .andExpect(jsonPath("$.createdAt").value("2026-05-12T18:30:00"));

        ArgumentCaptor<TrainingHubSession> sessionCaptor = ArgumentCaptor.forClass(TrainingHubSession.class);
        verify(repo).save(sessionCaptor.capture());

        TrainingHubSession saved = sessionCaptor.getValue();
        assertEquals(683, saved.getScore());
        assertEquals(80, saved.getCompletionRate());
        assertFalse(saved.getCompleted());
        assertEquals(5, saved.getClassifierAttempts());
        assertEquals(5, saved.getClassifierCorrect());
        assertEquals(25, saved.getClassifierBonusScore());
        assertEquals(saved.getPayload(), saved.getDetails());
        assertEquals(LocalDateTime.of(2026, 5, 12, 18, 30), saved.getCreatedAt());
    }

    @Test
    @DisplayName("POST /sessions clamps invalid negative inputs and classifier values predictably")
    void createSessionClampsInvalidValues() throws Exception {
        when(repo.save(any(TrainingHubSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("playerName", "Volunteer");
        requestBody.put("checkpointsVisited", 9);
        requestBody.put("checkpointsTotal", 5);
        requestBody.put("dialoguesCompleted", -4);
        requestBody.put("timePlayedSeconds", -15);
        requestBody.put("payload", Map.of("classifier", classifierPayload(6, -2, 99, -50)));

        mockMvc.perform(post("/api/training-hub/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkpointsVisited").value(5))
                .andExpect(jsonPath("$.checkpointsTotal").value(5))
                .andExpect(jsonPath("$.dialoguesCompleted").value(0))
                .andExpect(jsonPath("$.timePlayedSeconds").value(0))
                .andExpect(jsonPath("$.completionRate").value(100))
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.classifierAttempts").value(0))
                .andExpect(jsonPath("$.classifierCorrect").value(6))
                .andExpect(jsonPath("$.classifierBonusScore").value(30))
                .andExpect(jsonPath("$.score").value(830));

        ArgumentCaptor<TrainingHubSession> sessionCaptor = ArgumentCaptor.forClass(TrainingHubSession.class);
        verify(repo).save(sessionCaptor.capture());

        TrainingHubSession saved = sessionCaptor.getValue();
        assertEquals(5, saved.getCheckpointsVisited());
        assertEquals(5, saved.getCheckpointsTotal());
        assertEquals(0, saved.getDialoguesCompleted());
        assertEquals(0, saved.getTimePlayedSeconds());
        assertEquals(0, saved.getClassifierAttempts());
        assertEquals(6, saved.getClassifierCorrect());
        assertEquals(30, saved.getClassifierBonusScore());
        assertEquals(830, saved.getScore());
    }

    @Test
    @DisplayName("GET /sessions/leaderboard caps limit at 20 and defaults levelId")
    void leaderboardCapsLimitAndUsesDefaultLevel() throws Exception {
        TrainingHubSession session = sampleSession(7L, TrainingHubSession.DEFAULT_LEVEL_ID, 805, 120);
        when(repo.findByLevelIdOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(
                eq(TrainingHubSession.DEFAULT_LEVEL_ID),
                any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(session)));

        mockMvc.perform(get("/api/training-hub/sessions/leaderboard")
                .param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].levelId").value(TrainingHubSession.DEFAULT_LEVEL_ID));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findByLevelIdOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(
                eq(TrainingHubSession.DEFAULT_LEVEL_ID),
                pageableCaptor.capture());

        assertEquals(20, pageableCaptor.getValue().getPageSize());
    }

    @Test
    @DisplayName("GET /sessions/leaderboard uses the overall leaderboard when levelId is blank")
    void leaderboardUsesOverallQueryWhenLevelIdIsBlank() throws Exception {
        when(repo.findAllByOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sampleSession(7L, TrainingHubSession.DEFAULT_LEVEL_ID, 835, 90))));

        mockMvc.perform(get("/api/training-hub/sessions/leaderboard")
                .param("levelId", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].score").value(835));

        verify(repo).findAllByOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(any(Pageable.class));
    }

    @Test
    @DisplayName("GET /sessions/user/{personId} only returns that user's sessions")
    void userSessionsReturnRequestedUsersSessions() throws Exception {
        when(repo.findByPersonIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(
                sampleSession(7L, TrainingHubSession.DEFAULT_LEVEL_ID, 805, 120),
                sampleSession(7L, TrainingHubSession.DEFAULT_LEVEL_ID, 758, 142)));

        mockMvc.perform(get("/api/training-hub/sessions/user/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].personId").value(7))
                .andExpect(jsonPath("$[1].personId").value(7));

        verify(repo).findByPersonIdOrderByCreatedAtDesc(7L);
    }

    private TrainingHubSession sampleSession(Long personId, String levelId, int score, int timePlayedSeconds) {
        TrainingHubSession session = new TrainingHubSession();
        session.setId(1L);
        session.setPersonId(personId);
        session.setPlayerName("Volunteer");
        session.setLevelId(levelId);
        session.setCheckpointsVisited(5);
        session.setCheckpointsTotal(5);
        session.setDialoguesCompleted(5);
        session.setTimePlayedSeconds(timePlayedSeconds);
        session.setCompletionRate(100);
        session.setCompleted(true);
        session.setClassifierAttempts(5);
        session.setClassifierCorrect(5);
        session.setClassifierBonusScore(25);
        session.setScore(score);
        session.setDetails("{\"completionRate\":100,\"completed\":true,\"classifier\":{\"attempts\":5,\"correct\":5,\"bonusScore\":25}}");
        session.setPayload("{\"completionRate\":100,\"completed\":true,\"classifier\":{\"attempts\":5,\"correct\":5,\"bonusScore\":25}}");
        session.setCreatedAt(LocalDateTime.of(2026, 5, 12, 18, 30));
        return session;
    }

    private Map<String, Object> classifierPayload(int totalScenarios, int attempts, int correct, int bonusScore) {
        Map<String, Object> classifier = new LinkedHashMap<>();
        classifier.put("totalScenarios", totalScenarios);
        classifier.put("attempts", attempts);
        classifier.put("correct", correct);
        classifier.put("bonusScore", bonusScore);
        return classifier;
    }
}