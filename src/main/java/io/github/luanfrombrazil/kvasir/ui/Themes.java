package io.github.luanfrombrazil.kvasir.ui;

import javafx.animation.Transition;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The theme of the app: Escuro, Claro, Sépia, Catppuccin, Gruvbox, Nord, Solarized or Tokyo Night,
 * in their light and dark versions, each also in high contrast. Each is a class of
 * the root of every window ({@code dark}, {@code light}, {@code sepia}, and {@code contrast}),
 * whose block in kvasir.css gives the colors their values; {@link Palette} reads the same blocks
 * for what Java draws. A window may show the theme of a page instead: the reader with a light
 * page gives the whole window its tone.
 */
public final class Themes {

    public enum Theme {
        DARK("dark", "Escuro", true), LIGHT("light", "Claro", false), SEPIA("sepia", "Sépia", false),
        CATPPUCCIN_LATTE("catppuccin-latte", "Catppuccin Latte", false),
        CATPPUCCIN_FRAPPE("catppuccin-frappe", "Catppuccin Frappé", true),
        CATPPUCCIN_MACCHIATO("catppuccin-macchiato", "Catppuccin Macchiato", true),
        CATPPUCCIN_MOCHA("catppuccin-mocha", "Catppuccin Mocha", true),
        GRUVBOX_LIGHT("gruvbox-light", "Gruvbox Claro", false), GRUVBOX("gruvbox", "Gruvbox Escuro", true),
        NORD_LIGHT("nord-light", "Nord Claro", false), NORD("nord", "Nord", true),
        SOLARIZED_LIGHT("solarized-light", "Solarized Claro", false),
        SOLARIZED_DARK("solarized-dark", "Solarized Escuro", true),
        TOKYO_NIGHT_DAY("tokyo-night-day", "Tokyo Night Day", false), TOKYO_NIGHT("tokyo-night", "Tokyo Night", true),
        TOKYO_NIGHT_STORM("tokyo-night-storm", "Tokyo Night Storm", true),
        TOKYO_NIGHT_MOON("tokyo-night-moon", "Tokyo Night Moon", true),
        /** The user's own: the Escuro under the user's style sheet (see {@link #useCustom}). */
        CUSTOM("custom", "Customizado", true);

        public final String id;
        public final String label;
        /** Whether it is a dark theme, as a dark page of the reader is. */
        public final boolean dark;

        Theme(String id, String label, boolean dark) {
            this.id = id;
            this.label = label;
            this.dark = dark;
        }

        /** Whether it is dark; the Customizado is when its background is. */
        public boolean isDark() {
            if (this != CUSTOM) {
                return dark;
            }
            javafx.scene.paint.Color app = colors(this, false).get("-sb-app");
            return app == null || app.getBrightness() < 0.5;
        }

        public static Theme of(Object id) {
            for (Theme theme : values()) {
                if (theme.id.equals(id)) {
                    return theme;
                }
            }
            return DARK;
        }
    }

    public static final String CONTRAST = "contrast";

    private static Theme theme = Theme.DARK;
    private static boolean contrast;
    private static boolean installed;
    /** The user's style sheet for the Customizado, and its address as a scene takes it. */
    private static String customCss = "";
    private static String customUrl;
    private static final Map<Scene, Theme> pages = new WeakHashMap<>();
    private static final Map<Scene, Boolean> watched = new WeakHashMap<>();
    private static final List<Runnable> listeners = new ArrayList<>();

    private Themes() {
    }

    public static Theme theme() {
        return theme;
    }

    public static boolean contrast() {
        return contrast;
    }

    /** The classes of the root for this theme, as Palette reads them. */
    public static Set<String> classes(Theme theme, boolean contrast) {
        return contrast ? Set.of(theme.id, CONTRAST) : Set.of(theme.id);
    }

    /**
     * The themes as Aparência shows them, a row each: the light one and its dark equivalent side
     * by side, null where one has none (Sépia has no dark one, Frappé no light one). The
     * Customizado is not here: it goes under them.
     */
    public static List<Theme[]> pairs() {
        return List.of(new Theme[]{Theme.LIGHT, Theme.DARK}, new Theme[]{Theme.SEPIA, null},
                new Theme[]{Theme.CATPPUCCIN_LATTE, Theme.CATPPUCCIN_MOCHA},
                new Theme[]{null, Theme.CATPPUCCIN_FRAPPE}, new Theme[]{null, Theme.CATPPUCCIN_MACCHIATO},
                new Theme[]{Theme.GRUVBOX_LIGHT, Theme.GRUVBOX}, new Theme[]{Theme.NORD_LIGHT, Theme.NORD},
                new Theme[]{Theme.SOLARIZED_LIGHT, Theme.SOLARIZED_DARK},
                new Theme[]{Theme.TOKYO_NIGHT_DAY, Theme.TOKYO_NIGHT},
                new Theme[]{null, Theme.TOKYO_NIGHT_STORM}, new Theme[]{null, Theme.TOKYO_NIGHT_MOON});
    }

    /** The colors of the theme as Java draws them, with the user's style sheet for the Customizado. */
    public static Map<String, javafx.scene.paint.Color> colors(Theme theme, boolean contrast) {
        String css = Palette.stylesheet();
        if (theme == Theme.CUSTOM) {
            css += "\n" + customCss;
        }
        return Palette.parse(css, classes(theme, contrast));
    }

    /** The user's style sheet of the Customizado, "" when none. */
    public static String customCss() {
        return customCss;
    }

    /**
     * Takes the user's style sheet for the Customizado: its {@code .root} gives the colors new
     * values, as the blocks of kvasir.css do, and every other rule styles the app as any rule of
     * kvasir.css. The app shows it at once when the Customizado is in use.
     *
     * @throws IllegalArgumentException when a color of its {@code .root} is not one Java can read
     */
    public static void useCustom(String css) {
        String text = css == null ? "" : css;
        try {
            Palette.parse(Palette.stylesheet() + "\n" + text, classes(Theme.CUSTOM, true));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        customCss = text;
        customUrl = text.isBlank() ? null : "data:text/css;base64,"
                + java.util.Base64.getEncoder().encodeToString(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (theme == Theme.CUSTOM) {
            use(theme, contrast);
        }
    }

    /** Puts the theme on every window open now and on each one opened after. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getAddedSubList()) {
                    watch(window);
                }
            }
        });
        for (Window window : List.copyOf(Window.getWindows())) {
            watch(window);
        }
    }

    /** Changes the theme of the whole app, at once. */
    public static void use(Theme value, boolean highContrast) {
        theme = value;
        contrast = highContrast;
        Palette.use(classes(theme, contrast), theme == Theme.CUSTOM ? customCss : "");
        for (Window window : List.copyOf(Window.getWindows())) {
            apply(window.getScene());
        }
        for (Runnable listener : List.copyOf(listeners)) {
            listener.run();
        }
    }

    /** Called after each change of theme, for what Java draws to be drawn again. */
    public static void onChange(Runnable listener) {
        listeners.add(listener);
    }

    /**
     * The scene shows the theme of a page, as the reader does; null gives it the app's again.
     *
     * @return the background the window had, when it now goes slowly to a theme of another
     * brightness, for the page to come in as slowly over it; null when the change is at once
     */
    public static javafx.scene.paint.Color showPage(Scene scene, Theme page) {
        return showPage(scene, page, true);
    }

    /**
     * As showPage, with no slow change: for a book on the App page when the app changes its theme,
     * since the slow change is for opening a book, not for this.
     */
    public static void showPageAtOnce(Scene scene, Theme page) {
        showPage(scene, page, false);
    }

    private static javafx.scene.paint.Color showPage(Scene scene, Theme page, boolean mayFade) {
        if (scene == null) {
            return null;
        }
        Theme before = shown(scene);
        javafx.scene.paint.Color was = showing.containsKey(scene) ? showing.get(scene).get("-sb-app")
                : colors(before, contrast).get("-sb-app");
        if (page == null) {
            pages.remove(scene);
        } else {
            pages.put(scene, page);
        }
        apply(scene);
        Theme after = shown(scene);
        // From a light page to a dark app, or back: the colors go from one to the other slowly.
        if (mayFade && fading && before.isDark() != after.isDark()) {
            fade(scene, before, after);
            return was;
        }
        // A slow change still going would end on the colors it was going to, not these.
        stopFade(scene);
        return null;
    }

    /** How long the colors take to go from a light theme to a dark one, when a book asks for it. */
    public static final double FADE_SECONDS = 1.5;
    public static final double FADE_LEAST = 0.2;
    public static final double FADE_MOST = 5;
    private static boolean fading = true;
    private static double fadeSeconds = FADE_SECONDS;

    /** Whether the window goes slowly from a light theme to a dark one for a book (Aparência). */
    public static boolean fading() {
        return fading;
    }

    public static double fadeSeconds() {
        return fadeSeconds;
    }

    /** Turns the slow change on or off, and how long it takes, from 0.2 to 5 seconds. */
    public static void setFade(boolean on, double seconds) {
        fading = on;
        fadeSeconds = Double.isFinite(seconds) ? Math.max(FADE_LEAST, Math.min(FADE_MOST, seconds)) : FADE_SECONDS;
    }

    private static boolean flashWarning;

    /**
     * Whether opening a light book in a dark window asks first, with the transition off: the
     * "flashbang" of a white page all at once.
     */
    public static boolean flashWarning() {
        return flashWarning;
    }

    public static void setFlashWarning(boolean on) {
        flashWarning = on;
    }

    /** How long the slow change takes now. */
    public static javafx.util.Duration fade() {
        return javafx.util.Duration.seconds(fadeSeconds);
    }
    private static final Map<Scene, Transition> fades = new WeakHashMap<>();
    /** The colors a scene shows now in the middle of a fade, to start the next one from them. */
    private static final Map<Scene, Map<String, javafx.scene.paint.Color>> showing = new WeakHashMap<>();

    /** A fade still going stops, and the root gives up the colors it carried for it. */
    private static void stopFade(Scene scene) {
        Transition running = fades.remove(scene);
        if (running != null) {
            running.stop();
            showing.remove(scene);
            Parent root = scene.getRoot();
            if (root != null && root.getStyle() != null) {
                root.setStyle(root.getStyle().replaceAll("(?s)/\\*fade\\*/.*", ""));
            }
        }
    }

    /**
     * Goes from the colors of one theme to those of the other over {@link #fade()}: the root
     * carries every variable of the palette in its own style, each a mix of the two, and gives it
     * up at the end, when the classes of the new theme (already on it) give the same colors.
     */
    private static void fade(Scene scene, Theme from, Theme to) {
        Parent root = scene.getRoot();
        if (root == null) {
            return;
        }
        Transition running = fades.remove(scene);
        if (running != null) {
            running.stop();
        }
        Map<String, javafx.scene.paint.Color> start = showing.getOrDefault(scene, colors(from, contrast));
        Map<String, javafx.scene.paint.Color> end = colors(to, contrast);
        String own = root.getStyle() == null ? "" : root.getStyle().replaceAll("(?s)/\\*fade\\*/.*", "");
        double[] last = {-1};
        Transition fade = new Transition() {
            {
                setCycleDuration(fade());
                setInterpolator(javafx.animation.Interpolator.EASE_BOTH);
            }

            @Override
            protected void interpolate(double t) {
                // About 30 steps: each one sets the style of the whole window again.
                if (t < 1 && t - last[0] < 1.0 / 30) {
                    return;
                }
                last[0] = t;
                Map<String, javafx.scene.paint.Color> mix = new java.util.LinkedHashMap<>();
                StringBuilder style = new StringBuilder(own).append("/*fade*/");
                for (var entry : end.entrySet()) {
                    javafx.scene.paint.Color a = start.getOrDefault(entry.getKey(), entry.getValue());
                    javafx.scene.paint.Color color = a.interpolate(entry.getValue(), t);
                    mix.put(entry.getKey(), color);
                    style.append(entry.getKey()).append(": ").append(Palette.rgba(color)).append(';');
                }
                showing.put(scene, mix);
                root.setStyle(style.toString());
            }
        };
        fade.setOnFinished(e -> {
            fades.remove(scene);
            showing.remove(scene);
            root.setStyle(own);
        });
        fades.put(scene, fade);
        fade.playFromStart();
    }

    /**
     * The theme a window shows for a page of the reader: the app's own for the App page, and the
     * Escuro, the Claro or the Sépia for those pages, whatever the theme of the app.
     */
    public static Theme forPage(String page) {
        return switch (page) {
            case "app" -> theme;
            case "dark" -> Theme.DARK;
            case "light" -> Theme.LIGHT;
            default -> Theme.SEPIA;
        };
    }

    /** The theme the scene shows now. */
    public static Theme shown(Scene scene) {
        return pages.getOrDefault(scene, theme);
    }

    private static void watch(Window window) {
        apply(window.getScene());
        window.sceneProperty().addListener((seen, before, scene) -> apply(scene));
    }

    static void apply(Scene scene) {
        if (scene == null) {
            return;
        }
        if (watched.put(scene, Boolean.TRUE) == null) {
            scene.rootProperty().addListener((seen, before, root) -> {
                if (before != null) {
                    clear(before);
                }
                apply(scene);
            });
        }
        Parent root = scene.getRoot();
        if (root == null) {
            return;
        }
        clear(root);
        root.getStyleClass().addAll(classes(shown(scene), contrast));
        // A popup's box that carries the .root class itself (the Novo, the IA, the dark shade)
        // takes the theme too: without it, the .root block gives it the colors of the dark theme.
        for (javafx.scene.Node child : root.getChildrenUnmodifiable()) {
            if (child instanceof Parent box && box.getStyleClass().contains("root")) {
                clear(box);
                box.getStyleClass().addAll(classes(shown(scene), contrast));
            }
        }
        // Only when it changes: adding the sheet again would have JavaFX read the CSS again, at each tab.
        String wanted = shown(scene) == Theme.CUSTOM ? customUrl : null;
        scene.getStylesheets().removeIf(sheet -> sheet.startsWith("data:text/css") && !sheet.equals(wanted));
        if (wanted != null && !scene.getStylesheets().contains(wanted)) {
            scene.getStylesheets().add(wanted);
        }
    }

    private static void clear(Parent root) {
        for (Theme each : Theme.values()) {
            root.getStyleClass().remove(each.id);
        }
        root.getStyleClass().remove(CONTRAST);
    }
}
