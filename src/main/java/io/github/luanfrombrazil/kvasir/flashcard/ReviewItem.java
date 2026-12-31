package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One question of a flashcard and where it is in the spaced repetition (2.3.3). The scheduler
 * gives a new one at each answer; burying only hides it until a day.
 *
 * @param key        which question: "front", "back", "c:" and a gap's text, "r:" and a region's id
 * @param due        when it is asked next, or null while new
 * @param interval   the days until the next review, once in review
 * @param step       the short step it is in, while learning
 * @param ease       the factor of SM-2
 * @param stability  the days until the memory falls to 90%, for FSRS; 0 while unknown
 * @param difficulty from 1 to 10, for FSRS; 0 while unknown
 * @param buried     hidden until that day, or null
 * @param last       the last answer, or null
 */
public record ReviewItem(String key, Phase phase, Instant due, double interval, int step, double ease,
                         double stability, double difficulty, int reviews, int lapses, LocalDate buried,
                         Instant last) {

    public static final double START_EASE = 2.5;

    public static ReviewItem fresh(String key) {
        return new ReviewItem(key, Phase.NEW, null, 0, 0, START_EASE, 0, 0, 0, 0, null, null);
    }

    /** Whether it is asked now: new ones always are, the others once due; a buried one is not until its day. */
    public boolean dueAt(Instant now, LocalDate today) {
        if (buried != null && today.isBefore(buried)) {
            return false;
        }
        return phase == Phase.NEW || due == null || !due.isAfter(now);
    }

    public ReviewItem buriedUntil(LocalDate day) {
        return new ReviewItem(key, phase, due, interval, step, ease, stability, difficulty, reviews, lapses, day, last);
    }
}
