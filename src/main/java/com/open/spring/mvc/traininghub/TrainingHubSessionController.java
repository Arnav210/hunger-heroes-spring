package com.open.spring.mvc.traininghub;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.open.spring.mvc.person.Person;
import com.open.spring.mvc.person.PersonJpaRepository;

import lombok.Data;

@RestController
@RequestMapping("/api/training-hub")
public class TrainingHubSessionController {

    private static final int DEFAULT_LIMIT = 5;
    private static final int MAX_LIMIT = 20;

    @Autowired
    private TrainingHubSessionRepository repo;

    @Autowired
    private PersonJpaRepository personRepo;

    @Autowired
    private ObjectMapper objectMapper;

    @PostMapping("/sessions")
    public ResponseEntity<?> createSession(
            @RequestBody TrainingHubSessionRequest request,
            Authentication authentication) {
        Person authenticatedPerson = resolveAuthenticatedPerson(authentication);
        String playerName = resolvePlayerName(request.getPlayerName(), authenticatedPerson);
        String levelId = resolveLevelId(request.getLevelId());

        String validationMessage = validateRequest(request, playerName, levelId);
        if (validationMessage != null) {
            return badRequest(validationMessage);
        }

        TrainingHubSession session = new TrainingHubSession();
        session.setPlayerName(playerName);
        session.setLevelId(levelId);
        session.setCheckpointsVisited(request.getCheckpointsVisited());
        session.setCheckpointsTotal(request.getCheckpointsTotal());
        session.setDialoguesCompleted(request.getDialoguesCompleted());
        session.setTimePlayedSeconds(request.getTimePlayedSeconds());
        applyPersonLink(session, request, authenticatedPerson, authentication);

        StructuredSessionData structuredSessionData = buildStructuredSessionData(request);
        session.setClassifierAttempts(structuredSessionData.getClassifierAttempts());
        session.setClassifierCorrect(structuredSessionData.getClassifierCorrect());
        session.normalizeAndCompute();
        synchronizeStructuredData(session, structuredSessionData, request);

        try {
            session.setCreatedAt(resolveCreatedAt(request.getCreatedAt()));
        } catch (IllegalArgumentException exception) {
            return badRequest(exception.getMessage());
        }

        TrainingHubSession saved = repo.save(session);
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/sessions/leaderboard")
    public ResponseEntity<List<TrainingHubSession>> getLeaderboard(
            @RequestParam(required = false) String levelId,
            @RequestParam(defaultValue = "5") Integer limit) {
        int resolvedLimit = Math.min(MAX_LIMIT, Math.max(1, limit != null ? limit : DEFAULT_LIMIT));
        Pageable pageRequest = PageRequest.of(0, resolvedLimit);

        List<TrainingHubSession> sessions;
        if (levelId != null && levelId.isBlank()) {
            sessions = repo.findAllByOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(pageRequest).getContent();
        } else {
            String resolvedLevelId = resolveLevelId(levelId);
            sessions = repo.findByLevelIdOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(resolvedLevelId, pageRequest)
                    .getContent();
        }

        return ResponseEntity.ok(sessions);
    }

    @GetMapping("/sessions/user/{personId}")
    public ResponseEntity<List<TrainingHubSession>> getUserSessions(@PathVariable Long personId) {
        return ResponseEntity.ok(repo.findByPersonIdOrderByCreatedAtDesc(personId));
    }

    private String validateRequest(TrainingHubSessionRequest request, String playerName, String levelId) {
        if (!hasText(playerName)) {
            return "playerName is required";
        }
        if (playerName.length() > 100) {
            return "playerName must be at most 100 characters";
        }
        if (!hasText(levelId)) {
            return "levelId is required";
        }
        if (levelId.length() > 80) {
            return "levelId must be at most 80 characters";
        }
        if (request.getCheckpointsVisited() == null) {
            return "checkpointsVisited is required";
        }
        if (request.getCheckpointsTotal() == null) {
            return "checkpointsTotal is required";
        }
        if (request.getDialoguesCompleted() == null) {
            return "dialoguesCompleted is required";
        }
        if (request.getTimePlayedSeconds() == null) {
            return "timePlayedSeconds is required";
        }
        return null;
    }

    private void applyPersonLink(
            TrainingHubSession session,
            TrainingHubSessionRequest request,
            Person authenticatedPerson,
            Authentication authentication) {
        String authenticatedUid = resolveAuthenticatedUid(authentication);
        if (authenticatedPerson != null) {
            session.setPersonId(authenticatedPerson.getId());
            session.setPersonUid(authenticatedPerson.getUid());
            return;
        }
        if (hasText(authenticatedUid)) {
            session.setPersonUid(authenticatedUid);
            session.setPersonId(null);
            return;
        }

        session.setPersonId(request.getPersonId());
        session.setPersonUid(trimToNull(request.getPersonUid()));
    }

    private Person resolveAuthenticatedPerson(Authentication authentication) {
        String uid = resolveAuthenticatedUid(authentication);
        if (!hasText(uid)) {
            return null;
        }
        return personRepo.findByUid(uid);
    }

    private String resolveAuthenticatedUid(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UserDetails userDetails) {
            return trimToNull(userDetails.getUsername());
        }
        if (principal instanceof String principalName && !"anonymousUser".equals(principalName)) {
            return trimToNull(principalName);
        }
        return null;
    }

    private String resolvePlayerName(String requestedPlayerName, Person authenticatedPerson) {
        if (authenticatedPerson != null && hasText(authenticatedPerson.getName())) {
            return authenticatedPerson.getName().trim();
        }
        return trimToNull(requestedPlayerName);
    }

    private String resolveLevelId(String levelId) {
        String trimmedLevelId = trimToNull(levelId);
        return trimmedLevelId != null ? trimmedLevelId : TrainingHubSession.DEFAULT_LEVEL_ID;
    }

    private LocalDateTime resolveCreatedAt(String createdAt) {
        String trimmedCreatedAt = trimToNull(createdAt);
        if (trimmedCreatedAt == null) {
            return LocalDateTime.now();
        }

        try {
            return OffsetDateTime.parse(trimmedCreatedAt).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
        }

        try {
            return LocalDateTime.parse(trimmedCreatedAt);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("createdAt must be a valid ISO-8601 timestamp");
        }
    }

    private StructuredSessionData buildStructuredSessionData(TrainingHubSessionRequest request) {
        Map<String, Object> synchronizedPayload = new LinkedHashMap<>();
        boolean hasStructuredInput = mergeParsedDetails(synchronizedPayload, request.getDetails());

        if (request.getPayload() != null) {
            synchronizedPayload.putAll(request.getPayload());
            hasStructuredInput = true;
        }
        if (request.getCheckpoints() != null && !request.getCheckpoints().isEmpty()) {
            synchronizedPayload.put("checkpoints", request.getCheckpoints());
            hasStructuredInput = true;
        }

        Map<String, Object> classifierPayload = normalizeClassifierPayload(synchronizedPayload.get("classifier"));
        int classifierAttempts = nonNegativeInt(classifierPayload.get("attempts"));
        int classifierCorrect = clamp(
                intValue(classifierPayload.get("correct")),
                0,
                TrainingHubSession.MAX_CLASSIFIER_CORRECT);

        return new StructuredSessionData(
                synchronizedPayload,
                classifierPayload,
                hasStructuredInput,
                trimToNull(request.getDetails()),
                classifierAttempts,
                classifierCorrect);
    }

    private void synchronizeStructuredData(
            TrainingHubSession session,
            StructuredSessionData structuredSessionData,
            TrainingHubSessionRequest request) {
        if (!structuredSessionData.hasStructuredInput()) {
            session.setPayload(null);
            session.setDetails(trimToNull(request.getDetails()));
            return;
        }

        structuredSessionData.getPayload().put("completionRate", session.getCompletionRate());
        structuredSessionData.getPayload().put("completed", session.getCompleted());
        structuredSessionData.getClassifierPayload().put("attempts", session.getClassifierAttempts());
        structuredSessionData.getClassifierPayload().put("correct", session.getClassifierCorrect());
        structuredSessionData.getClassifierPayload().put("bonusScore", session.getClassifierBonusScore());
        structuredSessionData.getPayload().put("classifier", structuredSessionData.getClassifierPayload());

        String synchronizedJson = writeJson(structuredSessionData.getPayload());
        if (synchronizedJson == null) {
            session.setPayload(null);
            session.setDetails(structuredSessionData.getFallbackDetails());
            return;
        }

        session.setPayload(synchronizedJson);
        session.setDetails(synchronizedJson);
    }

    private boolean mergeParsedDetails(Map<String, Object> synchronizedPayload, String details) {
        String trimmedDetails = trimToNull(details);
        if (trimmedDetails == null) {
            return false;
        }

        try {
            Map<String, Object> parsedDetails = objectMapper.readValue(
                    trimmedDetails,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            if (parsedDetails != null) {
                synchronizedPayload.putAll(parsedDetails);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private Map<String, Object> normalizeClassifierPayload(Object classifierValue) {
        Map<String, Object> classifierPayload = toObjectMap(classifierValue);
        int normalizedAttempts = nonNegativeInt(classifierPayload.get("attempts"));
        int normalizedCorrect = clamp(
                intValue(classifierPayload.get("correct")),
                0,
                TrainingHubSession.MAX_CLASSIFIER_CORRECT);

        classifierPayload.put("attempts", normalizedAttempts);
        classifierPayload.put("correct", normalizedCorrect);
        classifierPayload.put(
                "bonusScore",
                normalizedCorrect * TrainingHubSession.CLASSIFIER_BONUS_MULTIPLIER);
        return classifierPayload;
    }

    private Map<String, Object> toObjectMap(Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (!(value instanceof Map<?, ?> rawMap)) {
            return result;
        }

        for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private String writeJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ignored) {
            return null;
        }
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String stringValue && hasText(stringValue)) {
            try {
                return Integer.parseInt(stringValue.trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private int nonNegativeInt(Object value) {
        return Math.max(0, intValue(value));
    }

    private int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private ResponseEntity<Map<String, String>> badRequest(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String trimToNull(String value) {
        if (!hasText(value)) {
            return null;
        }
        return value.trim();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TrainingHubSessionRequest {
        private Long personId;
        private String personUid;
        private String playerName;
        private String levelId;
        private Integer checkpointsVisited;
        private Integer checkpointsTotal;
        private Integer dialoguesCompleted;
        private Integer timePlayedSeconds;
        private Integer completionRate;
        private Boolean completed;
        private Integer score;
        private List<String> checkpoints;
        private String details;
        private Map<String, Object> payload;
        private String createdAt;
    }

    static class StructuredSessionData {
        private final Map<String, Object> payload;
        private final Map<String, Object> classifierPayload;
        private final boolean hasStructuredInput;
        private final String fallbackDetails;
        private final int classifierAttempts;
        private final int classifierCorrect;

        StructuredSessionData(
                Map<String, Object> payload,
                Map<String, Object> classifierPayload,
                boolean hasStructuredInput,
                String fallbackDetails,
                int classifierAttempts,
                int classifierCorrect) {
            this.payload = payload;
            this.classifierPayload = classifierPayload;
            this.hasStructuredInput = hasStructuredInput;
            this.fallbackDetails = fallbackDetails;
            this.classifierAttempts = classifierAttempts;
            this.classifierCorrect = classifierCorrect;
        }

        public Map<String, Object> getPayload() {
            return payload;
        }

        public Map<String, Object> getClassifierPayload() {
            return classifierPayload;
        }

        public boolean hasStructuredInput() {
            return hasStructuredInput;
        }

        public String getFallbackDetails() {
            return fallbackDetails;
        }

        public int getClassifierAttempts() {
            return classifierAttempts;
        }

        public int getClassifierCorrect() {
            return classifierCorrect;
        }
    }
}