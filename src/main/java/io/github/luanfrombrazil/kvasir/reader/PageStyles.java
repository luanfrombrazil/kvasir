package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the user changed in each page style, in Configurações › Biblioteca: the font of the text
 * and of the titles, the drop cap (how many lines high, or none, and in color or in the color of
 * the text) and the ornament under the titles of chapters. What was not changed is the style's own.
 */
public final class PageStyles {

    /**
     * @param body     the family of the text, or null for the style's own
     * @param titles   the family of the titles, or null for the style's own
     * @param dropCap  how many lines the first letter of a chapter takes, 0 for none
     * @param colored  the drop cap in the color of the style, or in the color of the text
     * @param ornament the ornament ❧ under the title of each chapter and part
     */
    public record Look(String body, String titles, int dropCap, boolean colored, boolean ornament) {

        public static final int MOST_LINES = 5;

        public Look {
            dropCap = Math.max(0, Math.min(MOST_LINES, dropCap));
            body = blank(body) ? null : body.strip();
            titles = blank(titles) ? null : titles.strip();
        }

        public Look withBody(String value) {
            return new Look(value, titles, dropCap, colored, ornament);
        }

        public Look withTitles(String value) {
            return new Look(body, value, dropCap, colored, ornament);
        }

        public Look withDropCap(int value) {
            return new Look(body, titles, value, colored, ornament);
        }

        public Look withColored(boolean value) {
            return new Look(body, titles, dropCap, value, ornament);
        }

        public Look withOrnament(boolean value) {
            return new Look(body, titles, dropCap, colored, value);
        }

        private static boolean blank(String value) {
            return value == null || value.isBlank();
        }
    }

    private static final Map<Style, Look> CHANGED = new EnumMap<>(Style.class);

    private PageStyles() {
    }

    /** The look the style has when the user changed nothing. */
    public static Look standard(Style style) {
        return switch (style) {
            case CLASSIC -> new Look(null, null, 2, true, true);
            case SIMPLE -> new Look(null, null, 3, false, false);
            default -> new Look(null, null, 0, true, false);
        };
    }

    /** The look of the style now: the user's, or its own. */
    public static Look of(Style style) {
        return CHANGED.getOrDefault(style, standard(style));
    }

    /** Keeps the user's look of the style; its own look, or null, takes the change away. */
    public static void set(Style style, Look look) {
        if (look == null || look.equals(standard(style))) {
            CHANGED.remove(style);
        } else {
            CHANGED.put(style, look);
        }
    }

    /** As kept in user.yaml: only the styles the user changed, by name. */
    public static Map<String, Object> data() {
        Map<String, Object> data = new LinkedHashMap<>();
        CHANGED.forEach((style, look) -> {
            Map<String, Object> one = new LinkedHashMap<>();
            if (look.body() != null) {
                one.put("body", look.body());
            }
            if (look.titles() != null) {
                one.put("titles", look.titles());
            }
            one.put("dropCap", look.dropCap());
            one.put("colored", look.colored());
            one.put("ornament", look.ornament());
            data.put(style.name(), one);
        });
        return data;
    }

    /** Takes the looks kept in user.yaml; a style or a value it does not know is left as it is. */
    public static void load(Map<?, ?> data) {
        CHANGED.clear();
        if (data == null) {
            return;
        }
        data.forEach((name, value) -> {
            Style style;
            try {
                style = Style.valueOf(String.valueOf(name));
            } catch (IllegalArgumentException unknown) {
                return;
            }
            if (!(value instanceof Map<?, ?> one)) {
                return;
            }
            Look standard = standard(style);
            set(style, new Look(text(one.get("body")), text(one.get("titles")),
                    one.get("dropCap") instanceof Number n ? n.intValue() : standard.dropCap(),
                    one.get("colored") instanceof Boolean b ? b : standard.colored(),
                    one.get("ornament") instanceof Boolean b ? b : standard.ornament()));
        });
    }

    private static String text(Object value) {
        return value instanceof String s ? s : null;
    }
}
