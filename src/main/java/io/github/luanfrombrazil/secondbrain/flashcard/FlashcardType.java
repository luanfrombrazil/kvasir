package io.github.luanfrombrazil.secondbrain.flashcard;

import java.util.Locale;

/** How a flashcard asks (2.3.3, D-115). The names are the same on every screen. */
public enum FlashcardType {
    BASIC("Básico"), CLOZE("Lacuna"), TYPE_ANSWER("Resposta"), CHOICE("Alternativas"), OCCLUSION("Oclusão");

    private final String label;

    FlashcardType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static FlashcardType fromKey(Object key) {
        for (FlashcardType type : values()) {
            if (type.key().equals(key)) {
                return type;
            }
        }
        return BASIC;
    }
}
