package io.github.luanfrombrazil.kvasir.ui;

import javafx.collections.MapChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.List;
import java.util.function.Consumer;

/**
 * The app draws its own title bar, as VS Code and Obsidian do, so what Windows did for the
 * window is done here: dragging by the bar, a double click to maximize, resizing by the
 * edges, and snapping to the top (maximize) or to a side (half of the screen).
 */
public final class WindowFrame {

    private static final double EDGE = 6;
    private static final double SNAP = 2;
    private static final double MIN_WIDTH = 900;
    private static final double MIN_HEIGHT = 560;
    private static final String RESTORE = "kvasir.restore";
    /** Set while the window fills the work area; a window snapped to a side is not maximized. */
    private static final String MAXIMIZED = "kvasir.maximized";

    private WindowFrame() {
    }

    /** The empty parts of the bar move the window; buttons and fields keep working as usual. */
    public static void makeDraggable(Node bar) {
        double[] grab = new double[2];
        boolean[] dragging = {false};
        bar.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            dragging[0] = e.getButton() == MouseButton.PRIMARY && !onControl(e, bar);
            Stage stage = stage(bar);
            if (dragging[0] && stage != null) {
                grab[0] = e.getScreenX() - stage.getX();
                grab[1] = e.getScreenY() - stage.getY();
            }
        });
        bar.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            Stage stage = stage(bar);
            if (!dragging[0] || stage == null) {
                return;
            }
            if (stage.getProperties().containsKey(RESTORE)) {
                // Leaving the maximized (or snapped) window: it comes back to its size under the mouse.
                Rectangle2D before = restoreBounds(stage);
                double ratio = grab[0] / stage.getWidth();
                restore(stage);
                grab[0] = before.getWidth() * ratio;
            }
            stage.setX(e.getScreenX() - grab[0]);
            stage.setY(e.getScreenY() - grab[1]);
        });
        bar.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            Stage stage = stage(bar);
            if (!dragging[0] || stage == null) {
                return;
            }
            dragging[0] = false;
            Rectangle2D area = screenOf(e.getScreenX(), e.getScreenY()).getVisualBounds();
            if (e.getScreenY() <= area.getMinY() + SNAP) {
                maximize(stage);
            } else if (e.getScreenX() <= area.getMinX() + SNAP) {
                snap(stage, new Rectangle2D(area.getMinX(), area.getMinY(), area.getWidth() / 2, area.getHeight()));
            } else if (e.getScreenX() >= area.getMaxX() - SNAP) {
                snap(stage, new Rectangle2D(area.getMinX() + area.getWidth() / 2, area.getMinY(),
                        area.getWidth() / 2, area.getHeight()));
            }
        });
        bar.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !onControl(e, bar)) {
                toggleMaximize(stage(bar));
            }
        });
        // Right click on the empty bar: the menu the system frame had (menus de contexto, 10).
        bar.addEventHandler(javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> {
            Stage stage = stage(bar);
            if (stage != null && !onControl(e.getTarget(), bar)) {
                systemMenu(stage).show(bar, e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
    }

    /** The edges and corners of the window resize it, as the system frame did. */
    public static void makeResizable(Stage stage, Scene scene) {
        Cursor[] edge = {Cursor.DEFAULT};
        double[] start = new double[6];
        boolean[] resizing = {false};
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, e -> {
            edge[0] = isMaximized(stage) ? Cursor.DEFAULT : edgeAt(scene, e.getSceneX(), e.getSceneY());
            scene.setCursor(edge[0] == Cursor.DEFAULT ? null : edge[0]);
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            resizing[0] = edge[0] != Cursor.DEFAULT && e.getButton() == MouseButton.PRIMARY;
            if (resizing[0]) {
                start[0] = e.getScreenX();
                start[1] = e.getScreenY();
                start[2] = stage.getX();
                start[3] = stage.getY();
                start[4] = stage.getWidth();
                start[5] = stage.getHeight();
                e.consume();
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            if (!resizing[0]) {
                return;
            }
            double dx = e.getScreenX() - start[0];
            double dy = e.getScreenY() - start[1];
            Cursor c = edge[0];
            if (List.of(Cursor.E_RESIZE, Cursor.NE_RESIZE, Cursor.SE_RESIZE).contains(c)) {
                stage.setWidth(Math.max(MIN_WIDTH, start[4] + dx));
            }
            if (List.of(Cursor.S_RESIZE, Cursor.SE_RESIZE, Cursor.SW_RESIZE).contains(c)) {
                stage.setHeight(Math.max(MIN_HEIGHT, start[5] + dy));
            }
            if (List.of(Cursor.W_RESIZE, Cursor.NW_RESIZE, Cursor.SW_RESIZE).contains(c)) {
                double width = Math.max(MIN_WIDTH, start[4] - dx);
                stage.setX(start[2] + start[4] - width);
                stage.setWidth(width);
            }
            if (List.of(Cursor.N_RESIZE, Cursor.NE_RESIZE, Cursor.NW_RESIZE).contains(c)) {
                double height = Math.max(MIN_HEIGHT, start[5] - dy);
                stage.setY(start[3] + start[5] - height);
                stage.setHeight(height);
            }
            e.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            if (resizing[0]) {
                resizing[0] = false;
                e.consume();
            }
        });
    }

    public static boolean isMaximized(Stage stage) {
        // Maximized by the app, or by Windows itself (Win + ↑).
        return stage != null && (stage.getProperties().containsKey(MAXIMIZED) || stage.isMaximized());
    }

    /**
     * Calls {@code update} with whether the node's window is maximized, now and on every change:
     * the button, a double click on the bar, a drag to the top of the screen or away from it.
     * The node may not be in a window yet; it starts following one as soon as it is.
     */
    public static void onMaximizedChanged(Node node, Consumer<Boolean> update) {
        MapChangeListener<Object, Object> listener = change -> {
            if (MAXIMIZED.equals(change.getKey())) {
                update.accept(change.wasAdded() || (node.getScene() != null && node.getScene().getWindow() instanceof Stage s && (s.isMaximized() || s.isFullScreen())));
            }
        };
        node.sceneProperty().flatMap(Scene::windowProperty).subscribe((before, now) -> {
            if (before instanceof Stage old) {
                old.getProperties().removeListener(listener);
            }
            if (now instanceof Stage stage) {
                stage.getProperties().addListener(listener);
                stage.maximizedProperty().addListener((o, was, is) -> update.accept(isMaximized(stage) || stage.isFullScreen()));
                stage.fullScreenProperty().addListener((o, was, is) -> update.accept(isMaximized(stage) || stage.isFullScreen()));
            }
            update.accept(now instanceof Stage stage && isMaximized(stage));
        });
    }

    /** Restaurar, Minimizar, Maximizar and Fechar, as in the menu of a window of Windows. */
    public static javafx.scene.control.ContextMenu systemMenu(Stage stage) {
        boolean maximized = isMaximized(stage);
        javafx.scene.control.MenuItem close = Menus.item("Fechar", () -> stage.fireEvent(
                new javafx.stage.WindowEvent(stage, javafx.stage.WindowEvent.WINDOW_CLOSE_REQUEST)));
        close.setAccelerator(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F4,
                javafx.scene.input.KeyCombination.ALT_DOWN));
        return Menus.menu(java.util.List.of(
                Menus.disabled(Menus.item("Restaurar", () -> restore(stage)), !maximized),
                Menus.item("Minimizar", () -> stage.setIconified(true)),
                Menus.disabled(Menus.item("Maximizar", () -> maximize(stage)), maximized),
                Menus.line(),
                close));
    }

    /** Fills the screen's work area, leaving the taskbar visible, or gives the old size back. */
    public static void toggleMaximize(Stage stage) {
        if (stage == null) {
            return;
        }
        if (isMaximized(stage)) {
            restore(stage);
        } else {
            maximize(stage);
        }
    }

    private static void maximize(Stage stage) {
        if (!stage.getProperties().containsKey(RESTORE)) {
            stage.getProperties().put(RESTORE,
                    new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()));
        }
        Rectangle2D area = screenOf(stage.getX() + stage.getWidth() / 2, stage.getY() + 10).getVisualBounds();
        apply(stage, area);
        stage.getProperties().put(MAXIMIZED, Boolean.TRUE);
    }

    private static void snap(Stage stage, Rectangle2D bounds) {
        stage.getProperties().remove(MAXIMIZED);
        if (!stage.getProperties().containsKey(RESTORE)) {
            stage.getProperties().put(RESTORE,
                    new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()));
        }
        apply(stage, bounds);
    }

    private static void restore(Stage stage) {
        if (stage.isMaximized()) {
            stage.setMaximized(false);
        }
        Rectangle2D bounds = restoreBounds(stage);
        stage.getProperties().remove(RESTORE);
        stage.getProperties().remove(MAXIMIZED);
        stage.setWidth(bounds.getWidth());
        stage.setHeight(bounds.getHeight());
    }

    private static Rectangle2D restoreBounds(Stage stage) {
        Object saved = stage.getProperties().get(RESTORE);
        return saved instanceof Rectangle2D r ? r
                : new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
    }

    private static void apply(Stage stage, Rectangle2D bounds) {
        stage.setX(bounds.getMinX());
        stage.setY(bounds.getMinY());
        stage.setWidth(bounds.getWidth());
        stage.setHeight(bounds.getHeight());
    }

    private static Screen screenOf(double x, double y) {
        return Screen.getScreensForRectangle(x, y, 1, 1).stream().findFirst().orElse(Screen.getPrimary());
    }

    private static Cursor edgeAt(Scene scene, double x, double y) {
        boolean left = x < EDGE;
        boolean right = x > scene.getWidth() - EDGE;
        boolean top = y < EDGE;
        boolean bottom = y > scene.getHeight() - EDGE;
        if (top && left) {
            return Cursor.NW_RESIZE;
        }
        if (top && right) {
            return Cursor.NE_RESIZE;
        }
        if (bottom && left) {
            return Cursor.SW_RESIZE;
        }
        if (bottom && right) {
            return Cursor.SE_RESIZE;
        }
        if (left) {
            return Cursor.W_RESIZE;
        }
        if (right) {
            return Cursor.E_RESIZE;
        }
        if (top) {
            return Cursor.N_RESIZE;
        }
        if (bottom) {
            return Cursor.S_RESIZE;
        }
        return Cursor.DEFAULT;
    }

    private static boolean onControl(MouseEvent e, Node bar) {
        return onControl(e.getTarget(), bar);
    }

    private static boolean onControl(Object target, Node bar) {
        for (Object n = target; n instanceof Node node && node != bar; n = node.getParent()) {
            if (node instanceof ButtonBase || node instanceof ComboBoxBase<?> || node instanceof TextInputControl) {
                return true;
            }
        }
        return false;
    }

    private static Stage stage(Node node) {
        return node.getScene() != null && node.getScene().getWindow() instanceof Stage s ? s : null;
    }
}
