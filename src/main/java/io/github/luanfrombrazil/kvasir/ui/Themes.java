package io.github.luanfrombrazil.kvasir.ui;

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
 * The theme of the app: Escuro, Claro or Sépia, each also in high contrast. Each is a class of
 * the root of every window ({@code dark}, {@code light}, {@code sepia}, and {@code contrast}),
 * whose block in kvasir.css gives the colors their values; {@link Palette} reads the same blocks
 * for what Java draws. A window may show the theme of a page instead: the reader with a light
 * page gives the whole window its tone.
 */
public final class Themes {

    public enum Theme {
        DARK("dark", "Escuro"), LIGHT("light", "Claro"), SEPIA("sepia", "Sépia");

        public final String id;
        public final String label;

        Theme(String id, String label) {
            this.id = id;
            this.label = label;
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
        Palette.use(classes(theme, contrast));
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

    /** The scene shows the theme of a page, as the reader does; null gives it the app's again. */
    public static void showPage(Scene scene, Theme page) {
        if (scene == null) {
            return;
        }
        if (page == null) {
            pages.remove(scene);
        } else {
            pages.put(scene, page);
        }
        apply(scene);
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
    }

    private static void clear(Parent root) {
        for (Theme each : Theme.values()) {
            root.getStyleClass().remove(each.id);
        }
        root.getStyleClass().remove(CONTRAST);
    }
}
