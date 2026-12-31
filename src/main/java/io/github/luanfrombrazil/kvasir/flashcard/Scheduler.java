package io.github.luanfrombrazil.kvasir.flashcard;

import java.time.Duration;
import java.time.Instant;

/** Decides when an item is asked again (2.3.3). FSRS is the default (D-92); SM-2 an option. */
public interface Scheduler {

    /** Short steps of the new items, and of a lapse. */
    Duration[] LEARNING = {Duration.ofMinutes(1), Duration.ofMinutes(10)};
    Duration[] RELEARNING = {Duration.ofMinutes(10)};

    /** The item after this answer, at that moment. */
    ReviewItem next(ReviewItem item, Answer answer, Instant now);

    /** How long until the item is asked again after this answer, as the button shows it. */
    default Duration wait(ReviewItem item, Answer answer, Instant now) {
        ReviewItem next = next(item, answer, now);
        return Duration.between(now, next.due());
    }

    /** "1 min", "10 min", "3 h", "4 dias", "2 meses", "1,5 anos". */
    static String describe(Duration wait) {
        long minutes = Math.max(1, Math.round(wait.toSeconds() / 60.0));
        if (minutes < 60) {
            return minutes + " min";
        }
        if (minutes < 24 * 60) {
            return Math.round(minutes / 60.0) + " h";
        }
        double days = minutes / (24.0 * 60);
        if (days < 30.5) {
            long d = Math.round(days);
            return d == 1 ? "1 dia" : d + " dias";
        }
        if (days < 365) {
            long months = Math.round(days / 30.4);
            return months == 1 ? "1 mês" : months + " meses";
        }
        double years = Math.round(days / 365 * 10) / 10.0;
        String shown = years == Math.floor(years) ? String.valueOf((long) years) : String.valueOf(years).replace('.', ',');
        return shown + (years == 1 ? " ano" : " anos");
    }

    static Scheduler of(String name, double retention) {
        return "sm2".equals(name) ? new Sm2() : new Fsrs(retention);
    }
}
