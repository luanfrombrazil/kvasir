package io.github.luanfrombrazil.kvasir.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

import java.util.List;

/**
 * The menus of a window behave as one: only one is open at a time, and any click elsewhere in
 * the window, a scroll or Esc closes it. Covers every context menu and popup the window opens
 * (graph, explorer, board, shelf, chips), without each of them having to do it.
 */
public final class PopupGuard {

    private static boolean watching;

    private PopupGuard() {
    }

    /** Closes the window's menus on a click, a scroll or Esc anywhere in that scene. */
    public static void install(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            // A press on the button that opened the menu only closes it, instead of opening it again.
            boolean onOpener = openerUnder(scene.getWindow(), e.getTarget());
            if (closeMenus(scene.getWindow(), null) && onOpener) {
                e.consume();
            }
        });
        scene.addEventFilter(ScrollEvent.SCROLL, e -> closeMenus(scene.getWindow(), null));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && closeMenus(scene.getWindow(), null)) {
                e.consume();
            }
        });
        watchNewMenus();
    }

    /** A menu that opens closes the one already open in the same window; its own submenus stay. */
    private static void watchNewMenus() {
        if (watching) {
            return;
        }
        watching = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window added : change.getAddedSubList()) {
                    if (added instanceof PopupWindow popup && isMenu(popup) && popup.getOwnerWindow() != null
                            && !(popup.getOwnerWindow() instanceof PopupWindow)) {
                        // The list cannot change while it reports a change.
                        Window owner = popup.getOwnerWindow();
                        javafx.application.Platform.runLater(() -> closeMenus(owner, popup));
                    }
                }
            }
        });
    }

    private static boolean openerUnder(Window owner, Object target) {
        if (!(target instanceof javafx.scene.Node node)) {
            return false;
        }
        for (Window window : Window.getWindows()) {
            if (window instanceof PopupWindow popup && isMenu(popup) && popup.getOwnerWindow() == owner
                    && popup.isShowing() && popup.getOwnerNode() instanceof javafx.scene.control.ButtonBase opener) {
                for (javafx.scene.Node at = node; at != null; at = at.getParent()) {
                    if (at == opener) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** @return whether a menu was open */
    private static boolean closeMenus(Window owner, PopupWindow keep) {
        if (owner == null) {
            return false;
        }
        boolean closed = false;
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != keep && window instanceof PopupWindow popup && isMenu(popup)
                    && popup.getOwnerWindow() == owner && popup.isShowing()) {
                popup.hide();
                closed = true;
            }
        }
        return closed;
    }

    /** Context menus and the app's own popups (Novo, icon picker); not tooltips or combo lists. */
    private static boolean isMenu(PopupWindow popup) {
        return (popup instanceof ContextMenu || popup.getClass() == Popup.class) && !(popup instanceof Tooltip);
    }
}
