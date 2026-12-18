package io.github.luanfrombrazil.kvasir.card;

import java.util.Random;

/**
 * The tape that holds a note-shaped card. Drawn once when the card is created and kept in its
 * file, so the note never changes its look (D-82). Chances: 50%, 24.4%, 18.3% and 7.3%.
 */
public enum NoteTape {
    CENTER("center", 50), OFFSET("offset", 24.4), TWO_CORNERS("twoCorners", 18.3), ONE_CORNER("oneCorner", 7.3);

    /** The largest tilt of the tape, in degrees, either way. */
    public static final double MAX_ANGLE = 4;

    private final String key;
    private final double weight;

    NoteTape(String key, double weight) {
        this.key = key;
        this.weight = weight;
    }

    public String key() {
        return key;
    }

    /** The chance of this tape, from 0 to 1. */
    public double chance() {
        double total = 0;
        for (NoteTape tape : values()) {
            total += tape.weight;
        }
        return weight / total;
    }

    public static NoteTape draw(Random random) {
        double pick = random.nextDouble();
        for (NoteTape tape : values()) {
            pick -= tape.chance();
            if (pick < 0) {
                return tape;
            }
        }
        return CENTER;
    }

    /** A small tilt, so no two notes look exactly alike. */
    public static double drawAngle(Random random) {
        return Math.round((random.nextDouble() * 2 - 1) * MAX_ANGLE * 10) / 10.0;
    }

    /** For a card made before the tapes existed: always the same tape for the same card. */
    public static NoteTape forId(String id) {
        return draw(new Random(id.hashCode()));
    }

    /** @return the tape with that vault name, or null */
    public static NoteTape fromKey(Object key) {
        if (key instanceof String text) {
            for (NoteTape tape : values()) {
                if (tape.key.equalsIgnoreCase(text.strip())) {
                    return tape;
                }
            }
        }
        return null;
    }
}
