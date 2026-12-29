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
 * changes everywhere.
 */
public final class Palette {

    static final String STYLESHEET = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";
    // Before the colors, which are read with them.
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)}");
    private static final Pattern VARIABLE = Pattern.compile("(-sb-[a-z0-9-]+)\\s*:\\s*([^;]+);");
    private static final Pattern REFERENCE = Pattern.compile("-sb-[a-z0-9-]+");
    private static final Map<String, Color> COLORS = read();

    // Backgrounds and surfaces
    public static final Color APP = color("-sb-app");
    public static final Color DEEP = color("-sb-deep");
    public static final Color PANEL = color("-sb-panel");
    public static final Color RAISED = color("-sb-raised");
    public static final Color SELECTED = color("-sb-selected");
    public static final Color COLUMN = color("-sb-column");
    public static final Color HOVER = color("-sb-hover");

    // Lines
    public static final Color BORDER = color("-sb-border");
    public static final Color GRID = color("-sb-grid");

    // Text
    public static final Color TEXT = color("-sb-text");
    public static final Color TEXT_2 = color("-sb-text-2");
    public static final Color TEXT_3 = color("-sb-text-3");

    // Accent and the states of a card
    public static final Color ACCENT = color("-sb-accent");
    public static final Color BLOCKED = color("-sb-blocked");
    public static final Color AVAILABLE = color("-sb-available");
    public static final Color DOING = color("-sb-doing");
    public static final Color DONE = color("-sb-done");

    // Light and shade
    public static final Color SHADE = color("-sb-shade");
    public static final Color VEIL = color("-sb-veil");
    public static final Color ON_COLOR = color("-sb-on-color");
    public static final Color KNOB = color("-sb-knob");
    public static final Color HOVER_VEIL = color("-sb-hover-veil");
    public static final Color ROW_HOVER = color("-sb-row-hover");
    public static final Color SHADOW = color("-sb-shadow");
    public static final Color SHADOW_SOFT = color("-sb-shadow-soft");
    public static final Color SHADOW_STRONG = color("-sb-shadow-strong");

    // Controls
    public static final Color PREVIEW_LIGHT = color("-sb-preview-light");
    public static final Color PREVIEW_LIGHT_PANEL = color("-sb-preview-light-panel");

    // Cards, boards, the calendar and focus
    public static final Color NO_STATE = color("-sb-no-state");
    public static final Color LOST_STATE = color("-sb-lost-state");
    public static final Color KIND = color("-sb-kind");
    public static final Color CALENDAR_FALLBACK = color("-sb-calendar-fallback");
    public static final Color STAR = color("-sb-star");
    public static final Color STAR_OFF = color("-sb-star-off");
    public static final Color PLAY = color("-sb-play");
    public static final Color BREAK = color("-sb-break");

    // The editor of notes
    public static final Color PAPER_DESK = color("-sb-paper-desk");
    public static final Color SHEET = color("-sb-sheet");

    // The reader and the shelf
    public static final Color ARTICLE_PAPER = color("-sb-article-paper");
    public static final Color ARTICLE_TEXT = color("-sb-article-text");
    public static final Color ARTICLE_RULE = color("-sb-article-rule");
    public static final Color ARTICLE_ABSTRACT = color("-sb-article-abstract");
    public static final Color READER_PAPER = color("-sb-reader-paper");
    public static final Color TEXT_SELECTION = color("-sb-text-selection");

    // The graph
    public static final Color EDGE = color("-sb-edge");
    public static final Color EDGE_HIGHLIGHT = color("-sb-edge-highlight");
    public static final Color LINK = color("-sb-link");
    public static final Color PROPOSAL = color("-sb-proposal");
    public static final Color PROPOSAL_TINT = color("-sb-proposal-tint");
    /** The suggestions of the author of a track (G-4), orange where the AI is teal. */
    public static final Color AUTHOR = color("-sb-author");
    public static final Color AUTHOR_TINT = color("-sb-author-tint");
    public static final Color AI_LIVE = color("-sb-ai-live");
    public static final Color ERROR_TINT = color("-sb-error-tint");
    public static final Color TRACK = color("-sb-track");
    public static final Color WELL = color("-sb-well");
    public static final Color PILE = color("-sb-pile");
    public static final Color TIP = color("-sb-tip");
    public static final Color GRAPH_GRID = color("-sb-graph-grid");
    public static final Color LATE = color("-sb-late");
    public static final Color TODAY = color("-sb-today");
    public static final Color STUB_SHADOW = color("-sb-stub-shadow");
    public static final Color CRUMPLED = color("-sb-crumpled");
    public static final Color CRUMPLED_LIGHT = color("-sb-crumpled-light");
    public static final Color CRUMPLED_DARK = color("-sb-crumpled-dark");
    public static final Color TAPE = color("-sb-tape");
    public static final Color TAPE_EDGE = color("-sb-tape-edge");
    public static final Color TOPIC_TEXT = color("-sb-topic-text");
    public static final Color TERMINAL = color("-sb-terminal");
    public static final Color TERMINAL_PROMPT = color("-sb-terminal-prompt");
    public static final Color MEDIA_WELL = color("-sb-media-well");
    public static final Color MEDIA_SHADE = color("-sb-media-shade");
    public static final Color MEDIA_OVERLAY = color("-sb-media-overlay");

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

    /** The same color with another opacity. */
    public static Color alpha(Color color, double opacity) {
        return Color.color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
    }

    /** {@code #rrggbb}, as an opaque color is written in a style or in a file. */
    public static String hex(Color color) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", channel(color.getRed()), channel(color.getGreen()),
                channel(color.getBlue()));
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

    /** Every variable of the {@code .root} blocks of kvasir.css, in the order written, with its color. */
    static Map<String, Color> colors() {
        return COLORS;
    }

    private static Map<String, Color> read() {
        try (InputStream in = Palette.class.getResourceAsStream(STYLESHEET)) {
            if (in == null) {
                throw new IllegalStateException(STYLESHEET + " is missing");
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The variables of the {@code .root} blocks of a style sheet, each turned into its color; one
     * may name another, as {@code -sb-doing: -sb-accent;}. A later block wins, as in CSS.
     */
    static Map<String, Color> parse(String css) {
        Map<String, String> values = new LinkedHashMap<>();
        Matcher rule = RULE.matcher(COMMENT.matcher(css).replaceAll(" "));
        while (rule.find()) {
            if (rule.group(1).strip().equals(".root")) {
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
