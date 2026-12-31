package io.github.luanfrombrazil.kvasir.flashcard;

import java.util.Locale;

/** Where an item of review is (2.3.3): never studied, in the short steps, in days, or learning again after a lapse. */
public enum Phase {
    NEW("Novo"), LEARNING("Aprendendo"), REVIEW("Revisão"), RELEARNING("Reaprendendo");

    private final String label;

    Phase(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Phase fromKey(Object key) {
        for (Phase phase : values()) {
            if (phase.key().equals(key)) {
                return phase;
            }
        }
        return NEW;
    }
}
