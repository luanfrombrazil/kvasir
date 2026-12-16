package io.github.luanfrombrazil.secondbrain.app;

import java.time.Duration;

/**
 * The suggestions of the notes' sections (D-57), and their pause: after a few X in a row the app
 * offers to hide them all for a day, a week, or until they are turned on again in the settings.
 */
final class GhostPause {

    /** How many X in a row bring the offer. */
    static final int STREAK = 3;
    /** The most time between two X of the same streak. */
    static final Duration GAP = Duration.ofSeconds(45);
    static final long FOREVER = Long.MAX_VALUE;

    private static long hiddenUntil;
    private static int streak;
    private static long last;

    private GhostPause() {
    }

    static boolean hidden(long now) {
        return now < hiddenUntil;
    }

    /** One X: true when this one closes the streak and the offer should show. */
    static boolean dismissed(long now) {
        streak = now - last <= GAP.toMillis() ? streak + 1 : 1;
        last = now;
        if (streak >= STREAK) {
            streak = 0;
            return true;
        }
        return false;
    }

    /** Hides them for this long; null is until they are turned on again. */
    static void hide(long now, Duration time) {
        hiddenUntil = time == null ? FOREVER : now + time.toMillis();
        streak = 0;
    }

    static void show() {
        hiddenUntil = 0;
        streak = 0;
    }

    static Object toData() {
        return hiddenUntil;
    }

    static void load(Object saved) {
        hiddenUntil = saved instanceof Number number ? number.longValue() : 0;
        streak = 0;
        last = 0;
    }
}
