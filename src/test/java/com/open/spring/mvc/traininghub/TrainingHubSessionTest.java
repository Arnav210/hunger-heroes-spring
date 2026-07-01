package com.open.spring.mvc.traininghub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TrainingHubSessionTest {

    @Test
    @DisplayName("normalizeAndCompute clamps invalid values and recomputes derived fields")
    void normalizeAndComputeClampsAndRecomputesDerivedFields() {
        TrainingHubSession session = new TrainingHubSession();
        session.setCheckpointsVisited(9);
        session.setCheckpointsTotal(5);
        session.setDialoguesCompleted(-4);
        session.setTimePlayedSeconds(-15);
        session.setClassifierAttempts(-2);
        session.setClassifierCorrect(99);
        session.setClassifierBonusScore(1);
        session.setCompletionRate(1);
        session.setCompleted(false);
        session.setScore(2);

        session.normalizeAndCompute();

        assertEquals(5, session.getCheckpointsVisited());
        assertEquals(5, session.getCheckpointsTotal());
        assertEquals(0, session.getDialoguesCompleted());
        assertEquals(0, session.getTimePlayedSeconds());
        assertEquals(0, session.getClassifierAttempts());
        assertEquals(6, session.getClassifierCorrect());
        assertEquals(30, session.getClassifierBonusScore());
        assertEquals(100, session.getCompletionRate());
        assertTrue(session.getCompleted());
        assertEquals(830, session.getScore());
    }

    @Test
    @DisplayName("normalizeAndCompute uses zero classifier bonus when classifier data is missing")
    void normalizeAndComputeDefaultsMissingClassifierData() {
        TrainingHubSession session = new TrainingHubSession();
        session.setCheckpointsVisited(4);
        session.setCheckpointsTotal(5);
        session.setDialoguesCompleted(4);
        session.setTimePlayedSeconds(142);

        session.normalizeAndCompute();

        assertEquals(80, session.getCompletionRate());
        assertFalse(session.getCompleted());
        assertEquals(658, session.getScore());
    }

    @Test
    @DisplayName("normalizeAndCompute adds classifier bonus to the server score formula")
    void normalizeAndComputeAppliesClassifierBonus() {
        TrainingHubSession session = new TrainingHubSession();
        session.setCheckpointsVisited(4);
        session.setCheckpointsTotal(5);
        session.setDialoguesCompleted(4);
        session.setTimePlayedSeconds(142);
        session.setClassifierAttempts(5);
        session.setClassifierCorrect(5);

        session.normalizeAndCompute();

        assertEquals(5, session.getClassifierAttempts());
        assertEquals(5, session.getClassifierCorrect());
        assertEquals(25, session.getClassifierBonusScore());
        assertEquals(683, session.getScore());
    }
}