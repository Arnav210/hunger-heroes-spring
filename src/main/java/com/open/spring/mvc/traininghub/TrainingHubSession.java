package com.open.spring.mvc.traininghub;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "training_hub_sessions")
public class TrainingHubSession {

    public static final String DEFAULT_LEVEL_ID = "training-hub-team-starter-map";
    public static final int MAX_CLASSIFIER_CORRECT = 6;
    public static final int CLASSIFIER_BONUS_MULTIPLIER = 5;

    private static final int CHECKPOINT_SCORE_VALUE = 100;
    private static final int DIALOGUE_SCORE_VALUE = 25;
    private static final int TIME_BONUS_CAP_SECONDS = 300;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long personId;

    private String personUid;

    @Column(length = 100)
    private String playerName;

    @Column(length = 80)
    private String levelId;

    private Integer checkpointsVisited;

    private Integer checkpointsTotal;

    private Integer dialoguesCompleted;

    private Integer timePlayedSeconds;

    private Integer completionRate;

    private Boolean completed;

    private Integer classifierAttempts;

    private Integer classifierCorrect;

    private Integer classifierBonusScore;

    private Integer score;

    @Lob
    private String details;

    @Lob
    private String payload;

    private LocalDateTime createdAt;

    public void normalizeAndCompute() {
        int normalizedTotal = Math.max(1, valueOrZero(checkpointsTotal));
        int normalizedVisited = Math.max(0, valueOrZero(checkpointsVisited));
        int normalizedDialogues = Math.max(0, valueOrZero(dialoguesCompleted));
        int normalizedTimePlayed = Math.max(0, valueOrZero(timePlayedSeconds));
        int normalizedClassifierAttempts = Math.max(0, valueOrZero(classifierAttempts));
        int normalizedClassifierCorrect = clamp(valueOrZero(classifierCorrect), 0, MAX_CLASSIFIER_CORRECT);
        int normalizedClassifierBonus = normalizedClassifierCorrect * CLASSIFIER_BONUS_MULTIPLIER;
        int baseScore = (normalizedVisited * CHECKPOINT_SCORE_VALUE)
                + (normalizedDialogues * DIALOGUE_SCORE_VALUE)
                + Math.max(0, TIME_BONUS_CAP_SECONDS - normalizedTimePlayed);

        normalizedVisited = Math.min(normalizedVisited, normalizedTotal);
        baseScore = (normalizedVisited * CHECKPOINT_SCORE_VALUE)
                + (normalizedDialogues * DIALOGUE_SCORE_VALUE)
                + Math.max(0, TIME_BONUS_CAP_SECONDS - normalizedTimePlayed);

        this.checkpointsTotal = normalizedTotal;
        this.checkpointsVisited = normalizedVisited;
        this.dialoguesCompleted = normalizedDialogues;
        this.timePlayedSeconds = normalizedTimePlayed;
        this.completionRate = (int) Math.round((normalizedVisited * 100.0) / normalizedTotal);
        this.completed = normalizedVisited >= normalizedTotal;
        this.classifierAttempts = normalizedClassifierAttempts;
        this.classifierCorrect = normalizedClassifierCorrect;
        this.classifierBonusScore = normalizedClassifierBonus;
        this.score = baseScore + normalizedClassifierBonus;
    }

    public static TrainingHubSession[] init() {
        LocalDateTime now = LocalDateTime.now();

        return new TrainingHubSession[] {
            seed(
                7L,
                "uid-demo-user",
                "Volunteer",
                5,
                5,
                5,
                118,
                6,
                6,
                "{\"checkpoints\":[\"WelcomeZone\",\"ArtZone\",\"CopyZone\",\"FlowZone\",\"WrapUpZone\"],\"completionRate\":100,\"completed\":true,\"source\":\"training-hub-web\",\"classifier\":{\"totalScenarios\":6,\"attempts\":6,\"correct\":6,\"bonusScore\":30}}",
                now.minusMinutes(18)
            ),
            seed(
                12L,
                "uid-fast-helper",
                "QuickGuide",
                5,
                5,
                4,
                90,
                5,
                5,
                "{\"checkpoints\":[\"WelcomeZone\",\"ArtZone\",\"CopyZone\",\"FlowZone\",\"WrapUpZone\"],\"completionRate\":100,\"completed\":true,\"source\":\"training-hub-web\",\"classifier\":{\"totalScenarios\":6,\"attempts\":5,\"correct\":5,\"bonusScore\":25}}",
                now.minusMinutes(9)
            ),
            seed(
                null,
                null,
                "PracticeRunner",
                4,
                5,
                4,
                142,
                5,
                5,
                "{\"checkpoints\":[\"WelcomeZone\",\"ArtZone\",\"CopyZone\",\"FlowZone\"],\"completionRate\":80,\"completed\":false,\"source\":\"training-hub-web\",\"classifier\":{\"totalScenarios\":6,\"attempts\":5,\"correct\":5,\"bonusScore\":25}}",
                now.minusMinutes(4)
            )
        };
    }

    private static TrainingHubSession seed(
            Long personId,
            String personUid,
            String playerName,
            int checkpointsVisited,
            int checkpointsTotal,
            int dialoguesCompleted,
            int timePlayedSeconds,
            int classifierAttempts,
            int classifierCorrect,
            String payload,
            LocalDateTime createdAt) {
        TrainingHubSession session = new TrainingHubSession();
        session.setPersonId(personId);
        session.setPersonUid(personUid);
        session.setPlayerName(playerName);
        session.setLevelId(DEFAULT_LEVEL_ID);
        session.setCheckpointsVisited(checkpointsVisited);
        session.setCheckpointsTotal(checkpointsTotal);
        session.setDialoguesCompleted(dialoguesCompleted);
        session.setTimePlayedSeconds(timePlayedSeconds);
        session.setClassifierAttempts(classifierAttempts);
        session.setClassifierCorrect(classifierCorrect);
        session.setDetails(payload);
        session.setPayload(payload);
        session.setCreatedAt(createdAt);
        session.normalizeAndCompute();
        return session;
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static int valueOrZero(Integer value) {
        return value != null ? value : 0;
    }
}