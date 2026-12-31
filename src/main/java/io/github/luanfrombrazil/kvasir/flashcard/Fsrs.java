package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Instant;

/**
 * FSRS 4.5 with its default weights (D-92): each item keeps a stability (in days) and a
 * difficulty, and the next review comes when the chance of remembering falls to the desired
 * retention.
 */
public final class Fsrs extends StepScheduler {

    static final double[] W = {0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031, 1.6474, 0.1367,
            1.0461, 2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755};
    private static final double DECAY = -0.5;
    private static final double FACTOR = 19.0 / 81;
    private static final double MAX_DAYS = 36500;

    private final double retention;

    /** @param retention the desired chance of remembering at the review, such as 0.9 */
    public Fsrs(double retention) {
        this(retention, LEARNING, RELEARNING, FlashcardSettings.MAX_DAYS);
    }

    /** With the short steps and the longest interval, in days. */
    public Fsrs(double retention, java.time.Duration[] learning, java.time.Duration[] relearning, int maxDays) {
        super(learning, relearning, maxDays);
        this.retention = Math.clamp(retention, 0.7, 0.99);
    }

    public double retention() {
        return retention;
    }

    /** The chance of remembering after t days, with that stability. */
    static double retrievability(double days, double stability) {
        return Math.pow(1 + FACTOR * days / stability, DECAY);
    }

    /** The days until the chance falls to the retention. */
    double interval(double stability) {
        return Math.min(MAX_DAYS, stability / FACTOR * (Math.pow(retention, 1 / DECAY) - 1));
    }

    private static double initialDifficulty(int grade) {
        return Math.clamp(W[4] - (grade - 3) * W[5], 1, 10);
    }

    private static double nextDifficulty(double difficulty, int grade) {
        double changed = difficulty - W[6] * (grade - 3);
        return Math.clamp(W[7] * initialDifficulty(3) + (1 - W[7]) * changed, 1, 10);
    }

    private static double recalled(double d, double s, double r, int grade) {
        double hard = grade == 2 ? W[15] : 1;
        double easy = grade == 4 ? W[16] : 1;
        return s * (1 + Math.exp(W[8]) * (11 - d) * Math.pow(s, -W[9]) * (Math.exp(W[10] * (1 - r)) - 1) * hard * easy);
    }

    private static double forgotten(double d, double s, double r) {
        return Math.min(s, W[11] * Math.pow(d, -W[12]) * (Math.pow(s + 1, W[13]) - 1) * Math.exp(W[14] * (1 - r)));
    }

    @Override
    Memory first(ReviewItem item, Answer answer) {
        return new Memory(W[answer.grade() - 1], initialDifficulty(answer.grade()), item.ease());
    }

    @Override
    Memory sameDay(ReviewItem item, Answer answer) {
        double s = item.stability() > 0 ? item.stability() : W[answer.grade() - 1];
        double d = item.difficulty() > 0 ? nextDifficulty(item.difficulty(), answer.grade())
                : initialDifficulty(answer.grade());
        return new Memory(s, d, item.ease());
    }

    @Override
    double graduate(ReviewItem item, Memory memory, Answer answer, boolean relearning) {
        double good = Math.max(1, Math.round(interval(memory.stability())));
        if (answer == Answer.EASY && !relearning) {
            return Math.max(good + 1, Math.round(interval(Math.max(memory.stability(), W[3]))));
        }
        return good;
    }

    @Override
    Review review(ReviewItem item, Answer answer, Instant now) {
        double s = item.stability() > 0 ? item.stability() : Math.max(0.1, item.interval());
        double d = item.difficulty() > 0 ? item.difficulty() : initialDifficulty(3);
        double r = retrievability(elapsed(item, now), s);
        if (answer == Answer.AGAIN) {
            return new Review(new Memory(forgotten(d, s, r), nextDifficulty(d, 1), item.ease()), 0);
        }
        // The three intervals in order: Difícil no longer than Bom, Fácil longer than Bom.
        double hard = Math.max(1, Math.round(interval(recalled(d, s, r, 2))));
        double good = Math.max(1, Math.round(interval(recalled(d, s, r, 3))));
        double easy = Math.max(1, Math.round(interval(recalled(d, s, r, 4))));
        hard = Math.min(hard, good);
        good = Math.max(good, hard + 1);
        easy = Math.max(easy, good + 1);
        double days = switch (answer) {
            case HARD -> hard;
            case EASY -> easy;
            default -> good;
        };
        return new Review(new Memory(recalled(d, s, r, answer.grade()), nextDifficulty(d, answer.grade()), item.ease()),
                days);
    }
}
