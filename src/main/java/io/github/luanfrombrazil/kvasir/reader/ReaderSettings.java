package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The choices of the Aa panel (D-86), the same for every book. The app keeps them as a map.
 *
 * @param size  the text size in pixels
 */
public record ReaderSettings(Theme theme, Style style, double size, Spacing spacing, Margins margins,
                             boolean justified, Mode mode) {

    public static final ReaderSettings DEFAULT = new ReaderSettings(Theme.APP, Style.LATEX_BOOK, 18, Spacing.NORMAL,
            Margins.NORMAL, true, Mode.SINGLE);

    public enum Theme {
        /** The colors of the theme of the app, whichever it is: the window stays as it is around it. */
        APP("App", null, null),
        LIGHT("Claro", "#ffffff", "#1f1f1f"), SEPIA("Sépia", "#f1e7d0", "#4a3b2a"),
        DARK("Escuro", null, "#d9d7d2");

        /** The least contrast of the faint text on the paper: still soft, and read at a glance. */
        private static final double FAINT_CONTRAST = 4;
        /** The background of the Escuro, the app's own Escuro, whatever theme the app is in. */
        private static final Color ESCURO = Palette.parse(Palette.stylesheet(), java.util.Set.of()).get("-sb-app");

        final String label;
        private final Color paper;
        private final Color ink;

        Theme(String label, String paper, String ink) {
            this.label = label;
            this.paper = paper == null ? null : Color.web(paper);
            this.ink = ink == null ? null : Color.web(ink);
        }

        /**
         * The color of the page: the App's is the background of the app's theme, the Escuro's is
         * the app's Escuro, as the window takes that theme around it.
         */
        public Color paper() {
            if (paper != null) {
                return paper;
            }
            if (this == APP) {
                return Palette.APP;
            }
            return ESCURO;
        }
        /** The color of the text: the app's own text on the App. */
        public Color ink() {
            return ink != null ? ink : Palette.TEXT;
        }

        /**
         * The color of what goes beside the text, as the number of the page: the ink half over the
         * paper, and more of it where that is not read well, as on the light themes and on the
         * Solarized, whose text is already soft.
         */
        public Color faint() {
            Color paper = paper();
            Color ink = ink();
            for (double share = 0.5; share < 1; share += 0.05) {
                Color mixed = paper.interpolate(ink, share);
                if (Palette.contrast(mixed, paper) >= FAINT_CONTRAST) {
                    return mixed;
                }
            }
            return ink;
        }

        /** Whether the page is dark, as the Escuro is, and the App when the app is in a dark theme. */
        public boolean isDark() {
            return this == DARK || this == APP && io.github.luanfrombrazil.kvasir.ui.Themes.theme().isDark();
        }

    }

    private static final class Fonts {
        static final List<String> LATIN_MODERN = List.of("Latin Modern Roman", "LM Roman 10", "CMU Serif", "Cambria", "Georgia");
    }

    /**
     * The page styles of D-86. The fonts are used when installed; otherwise the closest serif of
     * the system takes their place.
     */
    public enum Style {
        /** The {@code book} class. */
        LATEX_BOOK("Livro TeX", Fonts.LATIN_MODERN, null, true),
        /** The {@code article} class; the name stays as it was first saved. */
        LATEX("Artigo TeX", Fonts.LATIN_MODERN, null, true),
        CLASSIC("Clássico", List.of("EB Garamond", "Garamond", "Georgia"), null, false),
        MODERN("Ebook moderno", List.of("Literata", "Georgia"), null, false),
        TEXTBOOK("Livro didático", List.of("Source Serif 4", "Source Serif Pro", "Georgia"), "Roboto Medium", false),
        /** A plain book: a classic serif, the chapter in Cinzel over the page, a drop cap of three lines. */
        SIMPLE("Simples", List.of("EB Garamond", "Garamond", "Georgia"), "Cinzel", false);

        final String label;
        private final List<String> fonts;
        private final String headings;
        /** LaTeX: indented paragraphs with no space between them, and numbered sections. */
        final boolean latex;

        Style(String label, List<String> fonts, String headings, boolean latex) {
            this.label = label;
            this.fonts = fonts;
            this.headings = headings;
            this.latex = latex;
        }

        public String label() {
            return label;
        }

        /** The family of the text: the user's choice, when installed, or the style's own. */
        public String body() {
            List<String> installed = Font.getFamilies();
            String chosen = PageStyles.of(this).body();
            if (chosen != null && installed.contains(chosen)) {
                return chosen;
            }
            return ownBody();
        }

        /** The family of the text the style has of its own, the first of its fonts installed. */
        public String ownBody() {
            List<String> installed = Font.getFamilies();
            return fonts.stream().filter(installed::contains).findFirst().orElse("Serif");
        }

        /** The family of the titles: the user's choice, when installed, or the style's own. */
        public String headings() {
            String chosen = PageStyles.of(this).titles();
            if (chosen != null && Font.getFamilies().contains(chosen)) {
                return chosen;
            }
            return headings != null ? headings : PageStyles.of(this).body() != null ? body() : ownBody();
        }

        /** The family of the titles the style has of its own. */
        public String ownHeadings() {
            return headings != null ? headings : ownBody();
        }
    }

    public enum Spacing {
        COMPACT("Compacto", 1.35), NORMAL("Normal", 1.65), WIDE("Amplo", 1.95);

        final String label;
        final double lines;

        Spacing(String label, double lines) {
            this.label = label;
            this.lines = lines;
        }
    }

    public enum Margins {
        NONE("Nenhuma", 0, Double.MAX_VALUE), NARROW("Estreitas", 0.025, 1200), NORMAL("Normais", 0.05, 900),
        WIDE("Largas", 0.13, 720);

        final String label;
        /** The margin on each side, as a share of the room. */
        private final double side;
        /** The widest the column gets, so a line stays readable on a wide screen. */
        private final double widest;

        Margins(String label, double side, double widest) {
            this.label = label;
            this.side = side;
            this.widest = widest;
        }

        /**
         * The width of the column of text in this much room. Every margin is narrower than the
         * next one at any width, so each choice always changes the page; none takes all the room.
         */
        public double columnFor(double room) {
            return Math.min(widest, room * (1 - 2 * side));
        }
    }

    public enum Mode {
        SINGLE("Única"), DOUBLE("Dupla"), SCROLL("Rolagem");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    /**
     * The settings {@code base} with what changed from {@code before} to these: what one open book chose,
     * over the settings of every book, so that another book open with an older copy undoes nothing.
     */
    public ReaderSettings over(ReaderSettings before, ReaderSettings base) {
        return new ReaderSettings(theme != before.theme ? theme : base.theme, style != before.style ? style : base.style,
                size != before.size ? size : base.size, spacing != before.spacing ? spacing : base.spacing,
                margins != before.margins ? margins : base.margins,
                justified != before.justified ? justified : base.justified, mode != before.mode ? mode : base.mode);
    }

    public ReaderSettings with(Theme value) {
        return new ReaderSettings(value, style, size, spacing, margins, justified, mode);
    }

    public ReaderSettings with(Style value) {
        return new ReaderSettings(theme, value, size, spacing, margins, justified, mode);
    }

    public ReaderSettings withSize(double value) {
        return new ReaderSettings(theme, style, value, spacing, margins, justified, mode);
    }

    public ReaderSettings with(Spacing value) {
        return new ReaderSettings(theme, style, size, value, margins, justified, mode);
    }

    public ReaderSettings with(Margins value) {
        return new ReaderSettings(theme, style, size, spacing, value, justified, mode);
    }

    public ReaderSettings justified(boolean value) {
        return new ReaderSettings(theme, style, size, spacing, margins, value, mode);
    }

    public ReaderSettings with(Mode value) {
        return new ReaderSettings(theme, style, size, spacing, margins, justified, value);
    }

    public Map<String, Object> toData() {
        Map<String, Object> data = new HashMap<>();
        data.put("theme", theme.name());
        data.put("style", style.name());
        data.put("size", size);
        data.put("spacing", spacing.name());
        data.put("margins", margins.name());
        data.put("justified", justified);
        data.put("mode", mode.name());
        return data;
    }

    public static ReaderSettings of(Object value) {
        if (!(value instanceof Map<?, ?> data)) {
            return DEFAULT;
        }
        return new ReaderSettings(
                pick(Theme.class, data.get("theme"), DEFAULT.theme),
                pick(Style.class, data.get("style"), DEFAULT.style),
                data.get("size") instanceof Number n ? Math.max(12, Math.min(30, n.doubleValue())) : DEFAULT.size,
                pick(Spacing.class, data.get("spacing"), DEFAULT.spacing),
                pick(Margins.class, data.get("margins"), DEFAULT.margins),
                !(data.get("justified") instanceof Boolean b) || b,
                pick(Mode.class, data.get("mode"), DEFAULT.mode));
    }

    /** A page style as it was saved by its name, or the one given. */
    public static Style style(Object value, Style fallback) {
        return pick(Style.class, value, fallback);
    }

    private static <E extends Enum<E>> E pick(Class<E> type, Object value, E fallback) {
        try {
            return value == null ? fallback : Enum.valueOf(type, String.valueOf(value));
        } catch (IllegalArgumentException unknown) {
            return fallback;
        }
    }
}
