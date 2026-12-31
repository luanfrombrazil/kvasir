package io.github.luanfrombrazil.kvasir.flashcard;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The spaced repetition of 2.3.3, without the screen: schedulers, cloze, typed answer, and the line. */
class FlashcardCoreTest {

    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

    @Test
    void aNewItemGoesThroughTheStepsAndThenIntoDays() {
        for (Scheduler scheduler : List.of(new Fsrs(0.9), new Sm2())) {
            ReviewItem item = ReviewItem.fresh("front");
            assertEquals(Duration.ofMinutes(1), scheduler.wait(item, Answer.AGAIN, NOW));
            assertEquals("6 min", Scheduler.describe(scheduler.wait(item, Answer.HARD, NOW)), "between the two steps");
            assertEquals(Duration.ofMinutes(10), scheduler.wait(item, Answer.GOOD, NOW));
            assertTrue(scheduler.wait(item, Answer.EASY, NOW).toDays() >= 1);
            ReviewItem learning = scheduler.next(item, Answer.GOOD, NOW);
            assertEquals(Phase.LEARNING, learning.phase());
            ReviewItem review = scheduler.next(learning, Answer.GOOD, NOW.plus(Duration.ofMinutes(10)));
            assertEquals(Phase.REVIEW, review.phase(), scheduler.getClass().getSimpleName());
            assertTrue(review.interval() >= 1);
        }
    }

    @Test
    void inReviewTheAnswersAreInOrderAndAgainIsALapse() {
        for (Scheduler scheduler : List.of(new Fsrs(0.9), new Sm2())) {
            ReviewItem item = scheduler.next(scheduler.next(ReviewItem.fresh("front"), Answer.GOOD, NOW), Answer.GOOD,
                    NOW.plusSeconds(600));
            Instant later = item.due();
            long hard = scheduler.wait(item, Answer.HARD, later).toDays();
            long good = scheduler.wait(item, Answer.GOOD, later).toDays();
            long easy = scheduler.wait(item, Answer.EASY, later).toDays();
            assertTrue(hard <= good && good < easy, scheduler + ": " + hard + " " + good + " " + easy);
            assertTrue(good > item.interval(), "a good answer goes further");
            ReviewItem lapse = scheduler.next(item, Answer.AGAIN, later);
            assertEquals(Phase.RELEARNING, lapse.phase());
            assertEquals(1, lapse.lapses());
            assertEquals(Duration.ofMinutes(10), Duration.between(later, lapse.due()));
            ReviewItem back = scheduler.next(lapse, Answer.GOOD, lapse.due());
            assertEquals(Phase.REVIEW, back.phase());
        }
    }

    @Test
    void fsrsReachesTheRetentionAtTheInterval() {
        Fsrs fsrs = new Fsrs(0.9);
        assertEquals(10, fsrs.interval(10), 0.01, "at 90% the interval is the stability");
        assertEquals(0.9, Fsrs.retrievability(10, 10), 0.001);
        assertTrue(new Fsrs(0.8).interval(10) > fsrs.interval(10), "a lower retention waits longer");
    }

    @Test
    void theWaitsAreWrittenShort() {
        assertEquals("1 min", Scheduler.describe(Duration.ofSeconds(20)));
        assertEquals("10 min", Scheduler.describe(Duration.ofMinutes(10)));
        assertEquals("1 dia", Scheduler.describe(Duration.ofDays(1)));
        assertEquals("4 dias", Scheduler.describe(Duration.ofDays(4)));
        assertEquals("2 meses", Scheduler.describe(Duration.ofDays(61)));
        assertEquals("1,5 anos", Scheduler.describe(Duration.ofDays(548)));
    }

    @Test
    void theLacunaAsksEachGap() {
        String text = "A derivada de {x²} é {2x}{}.";
        assertEquals(2, Cloze.count(text), "an empty {} is not a gap");
        assertEquals("A derivada de [...] é 2x{}.", Cloze.plain(Cloze.question(text, 1)));
        assertEquals("A derivada de x² é [...]{}.", Cloze.plain(Cloze.question(text, 2)));
        List<Cloze.Piece> answer = Cloze.answer(text, 2);
        assertEquals("A derivada de x² é 2x{}.", Cloze.plain(answer));
        assertTrue(answer.stream().anyMatch(p -> p.marked() && p.text().equals("2x")));
        assertEquals("a {bc} d", Cloze.wrap("a bc d", 2, 4), "typing { over a selection wraps it");
        assertEquals("a {bc d", Cloze.wrap("a bc d", 2, 2));
        assertEquals("A derivada de x² é 2x{}.", Cloze.unmarked(text));
    }

    @Test
    void theTypedAnswerIsComparedLetterByLetter() {
        assertTrue(TypedAnswer.right(" Teorema  de Fubini ", "teorema de fubini"));
        List<TypedAnswer.Piece> pieces = TypedAnswer.compare("Fubni", "Fubini");
        assertEquals(List.of(new TypedAnswer.Piece("Fub", TypedAnswer.Kind.SAME),
                new TypedAnswer.Piece("i", TypedAnswer.Kind.MISSING), new TypedAnswer.Piece("ni", TypedAnswer.Kind.SAME)),
                pieces);
        assertTrue(TypedAnswer.compare("Fubinix", "Fubini").contains(new TypedAnswer.Piece("x", TypedAnswer.Kind.EXTRA)));
    }

    @Test
    void theLineComesInOrderWithinTheLimits() {
        Fsrs fsrs = new Fsrs(0.9);
        var a = List.of(new ReviewItem("front", Phase.REVIEW, NOW.minusSeconds(3600), 3, 0, 2.5, 3, 5, 2, 0, null,
                NOW.minus(Duration.ofDays(3))));
        var b = List.of(fsrs.next(ReviewItem.fresh("front"), Answer.AGAIN, NOW.minusSeconds(120)));
        var c = List.of(ReviewItem.fresh("front"), ReviewItem.fresh("back"));
        var d = List.of(ReviewItem.fresh("front").buriedUntil(LocalDate.of(2026, 12, 8)));
        List<Study.Source> sources = List.of(new Study.Source("a", a), new Study.Source("b", b), new Study.Source("c", c),
                new Study.Source("d", d));
        List<Study.Entry> line = Study.queue(sources, NOW, LocalDate.of(2026, 12, 7), 1, 200);
        assertEquals(List.of("b", "a", "c"), line.stream().map(Study.Entry::flashcardId).toList(),
                "learning first, then reviews, then one new; the buried waits");
        assertEquals(new Study.Today(1, 1, 1), Study.today(line));
        Study.Entry first = line.getFirst();
        ReviewItem again = fsrs.next(first.item(), Answer.AGAIN, NOW);
        List<Study.Entry> after = Study.answered(line, first, again, LocalDate.of(2026, 12, 7),
                moment -> moment.atZone(ZoneOffset.UTC).toLocalDate());
        assertEquals(3, after.size(), "a learning item due today comes back");
        assertFalse(after.getFirst().flashcardId().equals("b"), "not twice in a row");
    }
}
