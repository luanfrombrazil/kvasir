package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Duration;
import java.time.Instant;

/**
 * What both schedulers share: the short steps of the new items (1 min and 10 min) and of a lapse
 * (10 min), with Difícil between the steps; each scheduler decides the days in review.
 */
abstract class StepScheduler implements Scheduler {

    private final Duration[] learning;
    private final Duration[] relearning;
    /** No interval goes past this many days. */
    private final int maxDays;

    StepScheduler(Duration[] learning, Duration[] relearning, int maxDays) {
        this.learning = learning.length == 0 ? LEARNING : learning.clone();
        this.relearning = relearning.length == 0 ? RELEARNING : relearning.clone();
        this.maxDays = Math.max(1, maxDays);
    }

    /** The item's memory, as each scheduler keeps it: stability and difficulty, or the ease. */
    record Memory(double stability, double difficulty, double ease) {
    }

    /** The memory after the first answer of a new item. */
    abstract Memory first(ReviewItem item, Answer answer);

    /** The memory after an answer in the short steps, the same day. */
    abstract Memory sameDay(ReviewItem item, Answer answer);

    /** The days of the first review, when the item leaves the steps with Bom or Fácil. */
    abstract double graduate(ReviewItem item, Memory memory, Answer answer, boolean relearning);

    /** An answer in review; De novo comes here too, with the memory after the lapse. */
    abstract Review review(ReviewItem item, Answer answer, Instant now);

    /** What review decides: the memory after the answer, and the days until the next one (ignored for De novo). */
    record Review(Memory memory, double days) {
    }

    @Override
    public ReviewItem next(ReviewItem item, Answer answer, Instant now) {
        return switch (item.phase()) {
            case NEW -> steps(item, answer, now, learning, Phase.LEARNING, first(item, answer), 0, item.lapses());
            case LEARNING -> steps(item, answer, now, learning, Phase.LEARNING, sameDay(item, answer), item.step(),
                    item.lapses());
            case RELEARNING -> steps(item, answer, now, relearning, Phase.RELEARNING, sameDay(item, answer), item.step(),
                    item.lapses());
            case REVIEW -> {
                Review review = review(item, answer, now);
                if (answer == Answer.AGAIN) {
                    yield moved(item, Phase.RELEARNING, 0, now.plus(relearning[0]),
                            review.days() > 0 ? review.days() : item.interval(), review.memory(),
                            item.lapses() + 1, now);
                }
                yield inReview(item, review.days(), review.memory(), item.lapses(), now);
            }
        };
    }

    private ReviewItem steps(ReviewItem item, Answer answer, Instant now, Duration[] steps, Phase phase, Memory memory,
                             int step, int lapses) {
        step = Math.min(step, steps.length - 1);
        boolean relearning = phase == Phase.RELEARNING;
        return switch (answer) {
            case AGAIN -> moved(item, phase, 0, now.plus(steps[0]), item.interval(), memory, lapses, now);
            case HARD -> {
                Duration wait = step == 0
                        ? steps.length > 1 ? steps[0].plus(steps[1]).dividedBy(2) : steps[0].multipliedBy(3).dividedBy(2)
                        : steps[step];
                yield moved(item, phase, step, now.plus(wait), item.interval(), memory, lapses, now);
            }
            case GOOD -> step + 1 < steps.length
                    ? moved(item, phase, step + 1, now.plus(steps[step + 1]), item.interval(), memory, lapses, now)
                    : inReview(item, graduate(item, memory, answer, relearning), memory, lapses, now);
            case EASY -> inReview(item, graduate(item, memory, answer, relearning), memory, lapses, now);
        };
    }

    private static ReviewItem moved(ReviewItem item, Phase phase, int step, Instant due, double interval, Memory memory,
                                    int lapses, Instant now) {
        return new ReviewItem(item.key(), phase, due, interval, step, memory.ease(), memory.stability(),
                memory.difficulty(), item.reviews() + 1, lapses, null, now);
    }

    private ReviewItem inReview(ReviewItem item, double days, Memory memory, int lapses, Instant now) {
        long whole = Math.clamp(Math.round(days), 1, maxDays);
        return new ReviewItem(item.key(), Phase.REVIEW, now.plus(Duration.ofDays(whole)), whole, 0, memory.ease(),
                memory.stability(), memory.difficulty(), item.reviews() + 1, lapses, null, now);
    }

    /** The days since the last answer, at least 0. */
    static double elapsed(ReviewItem item, Instant now) {
        return item.last() == null ? item.interval() : Math.max(0, Duration.between(item.last(), now).toMinutes() / (24.0 * 60));
    }
}
