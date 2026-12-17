package io.github.luanfrombrazil.secondbrain.card;

import java.util.Locale;

/**
 * The type of a card, as the screens call it (D-117; it was the shape, D-82): how it is drawn and
 * what it shows. Deck, flashcard and file are of the app itself, so they are not offered here.
 */
public enum CardShape {
    CONTAINER("Módulo", "group"), TOPIC("Assunto", "card"), TASK("Atividade", "check-square"),
    NOTE("Nota", "note"), VIDEO("Vídeo", "video"), PROJECT("Projeto", "git-branch");

    private final String title;
    private final String icon;

    CardShape(String title, String icon) {
        this.title = title;
        this.icon = icon;
    }

    /** The name on the screens, such as Módulo. */
    public String title() {
        return title;
    }

    /** The icon of the type, in the menus and the explorer. */
    public String icon() {
        return icon;
    }

    /** The icon of a type, a missing one being the plain card. */
    public static String icon(CardShape shape) {
        return (shape == null ? TOPIC : shape).icon;
    }

    /** The name written in the vault, such as {@code container}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Reads the vault's name; anything missing or unknown is a topic, the plain card. */
    public static CardShape fromKey(Object key) {
        if (key instanceof String text) {
            for (CardShape shape : values()) {
                if (shape.key().equalsIgnoreCase(text.strip())) {
                    return shape;
                }
            }
        }
        return TOPIC;
    }
}
