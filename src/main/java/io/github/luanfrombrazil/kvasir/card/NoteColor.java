package io.github.luanfrombrazil.kvasir.card;

import java.util.Locale;

/** The colors a note-shaped card can take. A note without one is drawn grey. */
public enum NoteColor {
    YELLOW("#F2D16B"), PINK("#F29BB5"), GREEN("#7FC890"), BLUE("#8EC5F2"), LILAC("#C3A6F2");

    private final String hex;

    NoteColor(String hex) {
        this.hex = hex;
    }

    public String hex() {
        return hex;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return the color with that vault name, or null for none or an unknown one */
    public static NoteColor fromKey(Object key) {
        if (key instanceof String text) {
            for (NoteColor color : values()) {
                if (color.key().equalsIgnoreCase(text.strip())) {
                    return color;
                }
            }
        }
        return null;
    }
}
