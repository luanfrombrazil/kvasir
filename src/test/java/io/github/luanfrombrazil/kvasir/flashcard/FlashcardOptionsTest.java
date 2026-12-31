package io.github.luanfrombrazil.kvasir.flashcard;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The choices of Configurações › Flashcards, as the scheduler and the line follow them. */
class FlashcardOptionsTest {

    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

    @Test
    void theStepsAreWrittenAndReadBack() {
        assertEquals(List.of(1, 10, 60, 1440), FlashcardSettings.readSteps("1m 10 1h, 1d"));
        assertEquals("1m 10m 1h 1d", FlashcardSettings.writeSteps(List.of(1, 10, 60, 1440)));
        assertNull(FlashcardSettings.readSteps("1x"));
        assertNull(FlashcardSettings.readSteps(" "));
    }

    @Test
    void theSettingsComeBackFromTheirData() {
        FlashcardSettings changed = FlashcardSettings.DEFAULT.withSteps(List.of(2, 20), List.of(5))
                .withIntervals(2, 5, 180).withOrder(FlashcardSettings.MIXED, true).withDayStartHour(4)
                .withLeech(5, FlashcardSettings.SUSPEND).withReview(false, false, true);
        assertEquals(changed, FlashcardSettings.fromData(changed.toData()));
        assertEquals(FlashcardSettings.DEFAULT, FlashcardSettings.fromData(java.util.Map.of()));
    }

    @Test
    void theSchedulerFollowsTheStepsAndTheIntervals() {
        FlashcardSettings settings = FlashcardSettings.DEFAULT.withScheduler(FlashcardSettings.SM2)
                .withSteps(List.of(3), List.of(7)).withIntervals(2, 6, 30);
        Scheduler scheduler = settings.schedulerInUse();
        ReviewItem fresh = ReviewItem.fresh("front");
        assertEquals(Duration.ofMinutes(3), scheduler.wait(fresh, Answer.AGAIN, NOW));
        assertEquals(Duration.ofDays(2), scheduler.wait(fresh, Answer.GOOD, NOW), "one step: Bom graduates");
        assertEquals(Duration.ofDays(6), scheduler.wait(fresh, Answer.EASY, NOW));
        ReviewItem long_ = new ReviewItem("front", Phase.REVIEW, NOW, 25, 0, 2.5, 0, 0, 5, 0, null,
                NOW.minus(Duration.ofDays(25)));
        assertEquals(Duration.ofDays(30), scheduler.wait(long_, Answer.EASY, NOW), "never past the longest");
        assertEquals(Duration.ofMinutes(7), scheduler.wait(long_, Answer.AGAIN, NOW));
    }

    @Test
    void theNewCardsComeBeforeAfterOrAmongTheReviews() {
        List<Study.Source> sources = List.of(
                new Study.Source("r1", List.of(new ReviewItem("front", Phase.REVIEW, NOW.minusSeconds(60), 3, 0, 2.5,
                        0, 0, 1, 0, null, null))),
                new Study.Source("r2", List.of(new ReviewItem("front", Phase.REVIEW, NOW.minusSeconds(30), 3, 0, 2.5,
                        0, 0, 1, 0, null, null))),
                new Study.Source("n1", List.of(ReviewItem.fresh("front"))),
                new Study.Source("n2", List.of(ReviewItem.fresh("front"))));
        LocalDate today = LocalDate.of(2026, 12, 7);
        assertEquals(List.of("r1", "r2", "n1", "n2"), ids(Study.queue(sources, NOW, today, 9, 9,
                FlashcardSettings.AFTER, false)));
        assertEquals(List.of("n1", "n2", "r1", "r2"), ids(Study.queue(sources, NOW, today, 9, 9,
                FlashcardSettings.BEFORE, false)));
        List<String> mixed = ids(Study.queue(sources, NOW, today, 9, 9, FlashcardSettings.MIXED, false));
        assertEquals(4, mixed.size());
        assertFalse(mixed.subList(0, 2).containsAll(List.of("n1", "n2")), "the new ones are spread");
        assertFalse(mixed.subList(0, 2).containsAll(List.of("r1", "r2")), "the reviews are spread");
        assertEquals(ids(Study.queue(sources, NOW, today, 9, 9, FlashcardSettings.AFTER, true)),
                ids(Study.queue(sources, NOW, today, 9, 9, FlashcardSettings.AFTER, true)), "the same all day");
    }

    @Test
    void theDayTurnsAtItsHourAndALeechComesAfterItsLapses() {
        FlashcardSettings settings = FlashcardSettings.DEFAULT.withDayStartHour(4);
        assertEquals(LocalDate.of(2026, 12, 6), settings.studyDay(Instant.parse("2026-12-07T03:00:00Z"), ZoneOffset.UTC));
        assertEquals(LocalDate.of(2026, 12, 7), settings.studyDay(Instant.parse("2026-12-07T05:00:00Z"), ZoneOffset.UTC));
        assertTrue(settings.withLeech(3, FlashcardSettings.MARK).leech(3));
        assertFalse(settings.withLeech(3, FlashcardSettings.MARK).leech(2));
        assertFalse(settings.withLeech(0, FlashcardSettings.MARK).leech(50), "0 is never");
    }

    private static List<String> ids(List<Study.Entry> line) {
        return line.stream().map(Study.Entry::flashcardId).toList();
    }
}
