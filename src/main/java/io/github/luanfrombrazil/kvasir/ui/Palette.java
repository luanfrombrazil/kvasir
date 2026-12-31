package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.paint.Color;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The colors of the app, written once, in the {@code .root} block of kvasir.css: the style sheet
 * uses them as looked-up colors and what Java draws reads them from here. Each constant is the
 * variable of the same name ({@code TEXT_2} is {@code -sb-text-2}), so a color changed there
 * changes everywhere. A theme is a block such as {@code .root.light} or {@code .root.dark.contrast}
 * after it: {@link #use} reads the blocks of the theme in use, so the constants change with it.
 */
public final class Palette {

    static final String STYLESHEET = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";
    // Before the colors, which are read with them.
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)}");
    private static final Pattern VARIABLE = Pattern.compile("(-sb-[a-z0-9-]+)\\s*:\\s*([^;]+);");
    private static final Pattern REFERENCE = Pattern.compile("-sb-[a-z0-9-]+");
    private static Map<String, Color> COLORS = read(Set.of());

    // Backgrounds and surfaces
    public static Color APP = color("-sb-app");
    public static Color DEEP = color("-sb-deep");
    public static Color PANEL = color("-sb-panel");
    public static Color RAISED = color("-sb-raised");
    public static Color SELECTED = color("-sb-selected");
    public static Color COLUMN = color("-sb-column");
    public static Color HOVER = color("-sb-hover");

    // Lines
    public static Color BORDER = color("-sb-border");
    public static Color GRID = color("-sb-grid");

    // Text
    public static Color TEXT = color("-sb-text");
    public static Color TEXT_2 = color("-sb-text-2");
    public static Color TEXT_3 = color("-sb-text-3");

    // Accent and the states of a card
    public static Color ACCENT = color("-sb-accent");
    public static Color BLOCKED = color("-sb-blocked");
    public static Color AVAILABLE = color("-sb-available");
    public static Color DOING = color("-sb-doing");
    public static Color DONE = color("-sb-done");

    // Light and shade
    public static Color SHADE = color("-sb-shade");
    public static Color VEIL = color("-sb-veil");
    public static Color ON_COLOR = color("-sb-on-color");
    public static Color KNOB = color("-sb-knob");
    public static Color HOVER_VEIL = color("-sb-hover-veil");
    public static Color ROW_HOVER = color("-sb-row-hover");
    public static Color SHADOW = color("-sb-shadow");
    public static Color SHADOW_SOFT = color("-sb-shadow-soft");
    public static Color SHADOW_STRONG = color("-sb-shadow-strong");

    // Controls
    public static Color PREVIEW_LIGHT = color("-sb-preview-light");
    public static Color PREVIEW_LIGHT_PANEL = color("-sb-preview-light-panel");

    // Cards, boards, the calendar and focus
    public static Color NO_STATE = color("-sb-no-state");
    public static Color LOST_STATE = color("-sb-lost-state");
    public static Color KIND = color("-sb-kind");
    public static Color CALENDAR_FALLBACK = color("-sb-calendar-fallback");
    public static Color STAR = color("-sb-star");
    public static Color STAR_OFF = color("-sb-star-off");
    public static Color PLAY = color("-sb-play");
    public static Color BREAK = color("-sb-break");

    // The editor of notes
    public static Color PAPER_DESK = color("-sb-paper-desk");
    public static Color SHEET = color("-sb-sheet");

    // The reader and the shelf
    public static Color ARTICLE_PAPER = color("-sb-article-paper");
    public static Color ARTICLE_TEXT = color("-sb-article-text");
    public static Color ARTICLE_RULE = color("-sb-article-rule");
    public static Color ARTICLE_ABSTRACT = color("-sb-article-abstract");
    public static Color READER_PAPER = color("-sb-reader-paper");
    public static Color TEXT_SELECTION = color("-sb-text-selection");

    // The graph
    public static Color EDGE = color("-sb-edge");
    public static Color EDGE_HIGHLIGHT = color("-sb-edge-highlight");
    public static Color LINK = color("-sb-link");
    public static Color PROPOSAL = color("-sb-proposal");
    public static Color PROPOSAL_TINT = color("-sb-proposal-tint");
    /** The suggestions of the author of a track (G-4), orange where the AI is teal. */
    public static Color AUTHOR = color("-sb-author");
    public static Color AUTHOR_TINT = color("-sb-author-tint");
    public static Color AI_LIVE = color("-sb-ai-live");
    public static Color ERROR_TINT = color("-sb-error-tint");
    public static Color TRACK = color("-sb-track");
    public static Color WELL = color("-sb-well");
    public static Color PILE = color("-sb-pile");
    public static Color TIP = color("-sb-tip");
    public static Color GRAPH_GRID = color("-sb-graph-grid");
    public static Color LATE = color("-sb-late");
    public static Color TODAY = color("-sb-today");
    public static Color STUB_SHADOW = color("-sb-stub-shadow");
    public static Color CRUMPLED = color("-sb-crumpled");
    public static Color CRUMPLED_LIGHT = color("-sb-crumpled-light");
    public static Color CRUMPLED_DARK = color("-sb-crumpled-dark");
    public static Color TAPE = color("-sb-tape");
    public static Color TAPE_EDGE = color("-sb-tape-edge");
    public static Color TOPIC_TEXT = color("-sb-topic-text");
    public static Color TERMINAL = color("-sb-terminal");
    public static Color TERMINAL_PROMPT = color("-sb-terminal-prompt");
    public static Color MEDIA_WELL = color("-sb-media-well");
    public static Color MEDIA_SHADE = color("-sb-media-shade");
    public static Color MEDIA_OVERLAY = color("-sb-media-overlay");

    private Palette() {
    }

    /**
     * @param variable a variable of the {@code .root} block, such as {@code -sb-accent}
     * @throws IllegalArgumentException when kvasir.css has no such variable
     */
    public static Color color(String variable) {
        Color color = COLORS.get(variable);
        if (color == null) {
            throw new IllegalArgumentException("kvasir.css has no " + variable + " in .root");
        }
        return color;
    }

    /**
     * The variable that gives this color in the theme shown now, out of those asked in order, or
     * null: what is drawn in it can be written as the variable, to follow a change of theme.
     */
    public static String variableOf(Color color, java.util.List<String> variables) {
        for (String variable : variables) {
            if (color.equals(COLORS.get(variable))) {
                return variable;
            }
        }
        return null;
    }

    /** The same color with another opacity. */
    public static Color alpha(Color color, double opacity) {
        return Color.color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
    }

    /** {@code #rrggbb}, as an opaque color is written in a style or in a file. */
    public static String hex(Color color) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", channel(color.getRed()), channel(color.getGreen()),
                channel(color.getBlue()));
    }

    /** How far apart two colors are to the eye, from 1 (the same) to 21 (black on white), as WCAG measures it. */
    public static double contrast(Color one, Color other) {
        double a = luminance(one);
        double b = luminance(other);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(Color color) {
        return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
    }

    private static double linear(double channel) {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    /** {@code rgba(r,g,b,a)}, as a color with its opacity is written in a style. */
    public static String rgba(Color color) {
        return rgba(color, color.getOpacity());
    }

    /** {@code rgba(r,g,b,a)} of the color with that opacity. */
    public static String rgba(Color color, double opacity) {
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.2f)", channel(color.getRed()), channel(color.getGreen()),
                channel(color.getBlue()), opacity);
    }

    private static int channel(double value) {
        return (int) Math.round(value * 255);
    }

    /**
     * Reads the colors again with the blocks of these classes of the root, such as {@code light}
     * and {@code contrast}, and gives every constant its new color.
     */
    public static synchronized void use(Set<String> classes) {
        use(classes, "");
    }

    /** As {@link #use(Set)}, with another style sheet read after kvasir.css, as the user's theme is. */
    public static synchronized void use(Set<String> classes, String more) {
        COLORS = parse(more == null || more.isBlank() ? stylesheet() : stylesheet() + "\n" + more, classes);
        for (java.lang.reflect.Field field : Palette.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) && field.getType() == Color.class) {
                try {
                    field.set(null, color("-sb-" + field.getName().toLowerCase(Locale.ROOT).replace('_', '-')));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        apartTexts();
    }

    /**
     * The three colors of text as objects of their own, even when a theme gives two of them the
     * same color (the high contrast ones): an icon asked in TEXT_2 knows it is the secondary text,
     * and keeps that role when the theme changes, instead of guessing it by the color.
     */
    private static void apartTexts() {
        TEXT = new Color(TEXT.getRed(), TEXT.getGreen(), TEXT.getBlue(), TEXT.getOpacity());
        TEXT_2 = new Color(TEXT_2.getRed(), TEXT_2.getGreen(), TEXT_2.getBlue(), TEXT_2.getOpacity());
        TEXT_3 = new Color(TEXT_3.getRed(), TEXT_3.getGreen(), TEXT_3.getBlue(), TEXT_3.getOpacity());
    }

    static {
        apartTexts();
    }

    /** Every variable of the {@code .root} blocks of kvasir.css, in the order written, with its color. */
    static Map<String, Color> colors() {
        return COLORS;
    }

    private static Map<String, Color> read(Set<String> classes) {
        return parse(stylesheet(), classes);
    }

    /** The text of kvasir.css. */
    public static String stylesheet() {
        try (InputStream in = Palette.class.getResourceAsStream(STYLESHEET)) {
            if (in == null) {
                throw new IllegalStateException(STYLESHEET + " is missing");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The variables of the {@code .root} blocks of a style sheet, each turned into its color; one
     * may name another, as {@code -sb-doing: -sb-accent;}. A later block wins, as in CSS.
     */
    static Map<String, Color> parse(String css) {
        return parse(css, Set.of());
    }

    /**
     * As {@link #parse(String)}, with also the blocks of the root with these classes: a block
     * {@code .root.light.contrast} counts when both are in use. In the order written, as in CSS,
     * where the block of more classes is written after.
     */
    public static Map<String, Color> parse(String css, Set<String> classes) {
        Map<String, String> values = new LinkedHashMap<>();
        Matcher rule = RULE.matcher(COMMENT.matcher(css).replaceAll(" "));
        while (rule.find()) {
            if (isRoot(rule.group(1), classes)) {
                Matcher variable = VARIABLE.matcher(rule.group(2));
                while (variable.find()) {
                    values.put(variable.group(1), variable.group(2).strip());
                }
            }
        }
        Map<String, Color> colors = new LinkedHashMap<>();
        for (String name : values.keySet()) {
            colors.put(name, resolve(name, values, new HashSet<>()));
        }
        return Collections.unmodifiableMap(colors);
    }

    /** Whether one of the selectors of a rule is the root, alone or with classes all in use. */
    private static boolean isRoot(String selectors, Set<String> classes) {
        for (String selector : selectors.split(",")) {
            String[] parts = selector.strip().split("\\.", -1);
            if (parts.length < 2 || !parts[0].isEmpty() || !parts[1].equals("root")) {
                continue;
            }
            boolean all = true;
            for (int i = 2; i < parts.length; i++) {
                all &= classes.contains(parts[i]);
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    private static Color resolve(String name, Map<String, String> values, Set<String> seen) {
        String value = values.get(name);
        if (value == null) {
            throw new IllegalStateException("kvasir.css has no " + name + " in .root");
        }
        if (!seen.add(name)) {
            throw new IllegalStateException("kvasir.css: " + name + " names itself");
        }
        if (REFERENCE.matcher(value).matches()) {
            return resolve(value, values, seen);
        }
        return Color.web(value);
    }
}
