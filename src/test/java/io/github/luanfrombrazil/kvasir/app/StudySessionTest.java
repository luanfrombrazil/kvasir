package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings;
import io.github.luanfrombrazil.kvasir.flashcard.Fsrs;
import io.github.luanfrombrazil.kvasir.flashcard.Phase;
import io.github.luanfrombrazil.kvasir.flashcard.Study;
import io.github.luanfrombrazil.kvasir.flashcard.StudySession;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The study session and its settings (2.3.3), without the screen. */
class StudySessionTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    @Test
    void theSessionAsksEachQuestionAndBringsBackTheLearningOnes() {
        var cloze = List.of(io.github.luanfrombrazil.kvasir.flashcard.ReviewItem.fresh("c1"),
                io.github.luanfrombrazil.kvasir.flashcard.ReviewItem.fresh("c2"));
        Instant now = Instant.parse("2026-12-09T12:00:00Z");
        LocalDate today = now.atZone(UTC).toLocalDate();
        List<Study.Entry> line = Study.queue(List.of(new Study.Source("x", cloze)), now, today, 20, 200);
        StudySession session = new StudySession(line, new Fsrs(0.9), moment -> moment.atZone(UTC).toLocalDate());
        assertEquals("c1", session.current().item().key());
        assertEquals(1, session.position());
        assertEquals(2, session.total());
        Map<Answer, String> waits = session.waits(now);
        assertEquals("< 1 min", waits.get(Answer.AGAIN));
        assertEquals("10 min", waits.get(Answer.GOOD));
        Study.Entry after = session.answer(Answer.GOOD, now);
        assertEquals(Phase.LEARNING, after.item().phase());
        assertEquals("c2", session.current().item().key(), "the next question, not the same one again");
        assertEquals(3, session.total(), "c1 comes back today");
        Study.Entry buried = session.bury(now);
        assertEquals(today.plusDays(1), buried.item().buried());
        assertEquals("c1", session.current().item().key());
        session.answer(Answer.EASY, now);
        assertTrue(session.finished());
        assertNull(session.current());
    }

    @Test
    void aQuestionBuriedAfterMidnightBeforeTheDayTurnsComesBackOnTheNextDayOfStudy() {
        FlashcardSettings settings = FlashcardSettings.fromData(Map.of("dayStartHour", 4));
        // One in the morning of the 10th is still the day of study of the 9th, which turns at four.
        Instant now = Instant.parse("2026-12-10T01:00:00Z");
        LocalDate today = settings.studyDay(now, UTC);
        List<Study.Entry> line = Study.queue(List.of(new Study.Source("x",
                List.of(io.github.luanfrombrazil.kvasir.flashcard.ReviewItem.fresh("front")))), now, today, 20, 200);
        StudySession session = new StudySession(line, new Fsrs(0.9), moment -> settings.studyDay(moment, UTC));
        assertEquals(LocalDate.of(2026, 12, 10), session.bury(now).item().buried(),
                "it comes back at four on the 10th, not on the 11th");
    }

    @Test
    void theSettingsKeepTheirLimits() {
        FlashcardSettings settings = FlashcardSettings.fromData(Map.of("scheduler", "sm2", "retention", 0.5,
                "newPerDay", 10));
        assertEquals("sm2", settings.scheduler());
        assertEquals(0.7, settings.retention());
        assertEquals(10, settings.newPerDay());
        assertEquals(200, settings.reviewsPerDay());
        assertEquals(settings, FlashcardSettings.fromData(settings.toData()));
        assertEquals(FlashcardSettings.DEFAULT, FlashcardSettings.fromData(null));
    }
}
