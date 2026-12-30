package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Instant;

/** SM-2 as Anki does it: an ease per item, 2.5 at the start, never under 1.3. */
public final class Sm2 extends StepScheduler {

    private static final double MIN_EASE = 1.3;

    private final int graduatingDays;
    private final int easyDays;

    public Sm2() {
        this(LEARNING, RELEARNING, FlashcardSettings.MAX_DAYS, 1, 4);
    }

    /** With the steps, the longest interval, and the first intervals of Bom and Fácil, in days. */
    public Sm2(java.time.Duration[] learning, java.time.Duration[] relearning, int maxDays, int graduatingDays,
               int easyDays) {
        super(learning, relearning, maxDays);
        this.graduatingDays = Math.max(1, graduatingDays);
        this.easyDays = Math.max(this.graduatingDays, easyDays);
    }

    @Override
    Memory first(ReviewItem item, Answer answer) {
        return new Memory(0, 0, item.ease() <= 0 ? ReviewItem.START_EASE : item.ease());
    }

    @Override
    Memory sameDay(ReviewItem item, Answer answer) {
        return first(item, answer);
    }

    @Override
    double graduate(ReviewItem item, Memory memory, Answer answer, boolean relearning) {
        if (relearning) {
            return Math.max(1, item.interval());
        }
        return answer == Answer.EASY ? easyDays : graduatingDays;
    }

    @Override
    Review review(ReviewItem item, Answer answer, Instant now) {
        double ease = item.ease() <= 0 ? ReviewItem.START_EASE : item.ease();
        double interval = Math.max(1, item.interval());
        if (answer == Answer.AGAIN) {
            return new Review(new Memory(0, 0, Math.max(MIN_EASE, ease - 0.2)), 1);
        }
        double hard = Math.max(interval + 1, Math.round(interval * 1.2));
        double good = Math.max(hard + 1, Math.round(interval * ease));
        double easy = Math.max(good + 1, Math.round(interval * ease * 1.3));
        return switch (answer) {
            case HARD -> new Review(new Memory(0, 0, Math.max(MIN_EASE, ease - 0.15)), hard);
            case EASY -> new Review(new Memory(0, 0, ease + 0.15), easy);
            default -> new Review(new Memory(0, 0, ease), good);
        };
    }
}
