package com.quizverse.attempt.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Attempt aggregate state machine (report: state diagram + state transition table).
 * Every allowed transition is exercised once; every forbidden one must throw (negative tests).
 * Time is passed in explicitly, so the tests are deterministic.
 */
@DisplayName("Attempt state machine")
class AttemptTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    static Attempt newAttempt(int durationSeconds) {
        QuizSnapshot quiz = new QuizSnapshot("q-1");
        quiz.update("Genel Kültür", "PUBLISHED", durationSeconds, 2, 40.0, "[]");
        return Attempt.create("user-1", "Deniz", quiz);
    }

    static Attempt active(int durationSeconds) {
        Attempt a = newAttempt(durationSeconds);
        a.activate(T0);
        return a;
    }

    @Nested
    @DisplayName("Valid transitions")
    class Valid {

        @Test
        @DisplayName("create -> PENDING with the quiz's cost, duration and max score copied")
        void createIsPending() {
            Attempt a = newAttempt(300);
            assertEquals(Attempt.Status.PENDING, a.getStatus());
            assertEquals(2, a.getCreditCost());
            assertEquals(300, a.getDurationSeconds());
            assertEquals(40.0, a.getMaxScore().doubleValue(), 1e-9);
            assertNotNull(a.getId());
        }

        @Test
        @DisplayName("PENDING -> ACTIVE sets the server-side deadline = start + duration")
        void activateSetsDeadline() {
            Attempt a = active(300);
            assertEquals(Attempt.Status.ACTIVE, a.getStatus());
            assertEquals(T0, a.getStartedAt());
            assertEquals(T0.plusSeconds(300), a.getDeadline());
        }

        @Test
        @DisplayName("PENDING -> REJECTED keeps the saga's reason (e.g. INSUFFICIENT_CREDITS)")
        void rejectKeepsReason() {
            Attempt a = newAttempt(300);
            a.reject("INSUFFICIENT_CREDITS");
            assertEquals(Attempt.Status.REJECTED, a.getStatus());
            assertEquals("INSUFFICIENT_CREDITS", a.getRejectionReason());
        }

        @Test
        @DisplayName("PENDING -> CANCELLED")
        void cancel() {
            Attempt a = newAttempt(300);
            a.cancel();
            assertEquals(Attempt.Status.CANCELLED, a.getStatus());
        }

        @Test
        @DisplayName("ACTIVE -> SUBMITTED records score, correct count and time taken")
        void submit() {
            Attempt a = active(300);
            a.complete(false, T0.plusSeconds(95), 30.0, 3, false, "{}", true);
            assertEquals(Attempt.Status.SUBMITTED, a.getStatus());
            assertEquals(95, a.getTimeTakenSeconds());
            assertEquals(30.0, a.getScore().doubleValue(), 1e-9);
            assertEquals(3, a.getCorrectCount());
            assertTrue(a.getFirstAttempt());
            assertTrue(a.isCompleted());
        }

        @Test
        @DisplayName("ACTIVE -> EXPIRED caps submittedAt at the deadline (a late request cannot add time)")
        void expiredIsCappedAtDeadline() {
            Attempt a = active(60);
            a.complete(true, T0.plusSeconds(500), 10.0, 1, false, "{}", true);
            assertEquals(Attempt.Status.EXPIRED, a.getStatus());
            assertEquals(T0.plusSeconds(60), a.getSubmittedAt());
            assertEquals(60, a.getTimeTakenSeconds());
        }

        @Test
        @DisplayName("Rescore after manual grading updates the score of a completed attempt")
        void rescoreCompleted() {
            Attempt a = active(300);
            a.complete(false, T0.plusSeconds(10), 20.0, 2, true, "{}", true);
            a.rescore(28.0, 3, false, "{\"e1\":8}");
            assertEquals(28.0, a.getScore().doubleValue(), 1e-9);
            assertFalse(a.isPendingReview());
        }
    }

    @Nested
    @DisplayName("Forbidden transitions throw IllegalStateException")
    class Forbidden {

        @Test
        void activateTwice() {
            Attempt a = active(300);
            assertThrows(IllegalStateException.class, () -> a.activate(T0));
        }

        @Test
        void submitWhilePending() {
            Attempt a = newAttempt(300);
            assertThrows(IllegalStateException.class, () -> a.complete(false, T0, 0, 0, false, "{}", true));
        }

        @Test
        void submitTwice() {
            Attempt a = active(300);
            a.complete(false, T0.plusSeconds(5), 0, 0, false, "{}", true);
            assertThrows(IllegalStateException.class, () -> a.complete(false, T0.plusSeconds(6), 0, 0, false, "{}", true));
        }

        @Test
        void rejectAfterActivation() {
            Attempt a = active(300);
            assertThrows(IllegalStateException.class, () -> a.reject("LATE_REPLY"));
        }

        @Test
        void cancelAfterActivation() {
            Attempt a = active(300);
            assertThrows(IllegalStateException.class, a::cancel);
        }

        @Test
        void rescoreBeforeCompletion() {
            Attempt a = active(300);
            assertThrows(IllegalStateException.class, () -> a.rescore(1, 1, false, "{}"));
        }
    }

    /**
     * Boundary value analysis around the deadline (duration 60 s, grace 2 s):
     * answers are accepted strictly before deadline + grace; the attempt is overdue from the deadline on.
     */
    @ParameterizedTest(name = "t = start + {0}s -> accepts={1}, overdue={2}")
    @CsvSource({
            "0,   true,  false",
            "59,  true,  false",
            "60,  true,  true",
            "61,  true,  true",
            "62,  false, true",
            "120, false, true"
    })
    @DisplayName("Deadline boundaries")
    void deadlineBoundaries(int secondsAfterStart, boolean accepts, boolean overdue) {
        Attempt a = active(60);
        Instant now = T0.plusSeconds(secondsAfterStart);
        assertEquals(accepts, a.acceptsAnswers(now, 2));
        assertEquals(overdue, a.isOverdue(now));
    }

    @Test
    @DisplayName("A PENDING attempt never accepts answers")
    void pendingDoesNotAcceptAnswers() {
        Attempt a = newAttempt(60);
        assertFalse(a.acceptsAnswers(T0, 2));
        assertFalse(a.isOverdue(T0.plusSeconds(3600)));
    }
}
