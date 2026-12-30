package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.effect.Effect;
import javafx.scene.layout.Background;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * The shadows of the menus, lists and popups that open in a window of their own (right-click
 * menus, the lists of a choice, tooltips, the app's popups). Such a window has no shadow
 * around it: a transparent margin for one shows as a grey box under XWayland. The shadow is drawn
 * instead in the window under it, at the place of the popup, as the menu of the Foco does.
 * Aparência › Sombras turns off all the shadows of the app.
 */
public final class PopupShadows {

    /** The class of every scene's root while the shadows are off. */
    public static final String OFF = "no-shadows";
    private static final String KEPT = "kvasir.popup-shadow";
    private static boolean installed;
    private static boolean shown = true;

    private PopupShadows() {
    }

    public static boolean shown() {
        return shown;
    }

    /** Turns the shadows of the app on or off, at once. */
    public static void setShown(boolean value) {
        shown = value;
        for (Window window : List.copyOf(Window.getWindows())) {
            mark(window.getScene());
        }
    }

    /** Watches every popup the app opens from now on. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window added : change.getAddedSubList()) {
                    mark(added.getScene());
                    if (added instanceof PopupWindow popup) {
                        // Once now, and once after the first layout, when its style is surely on.
                        follow(popup);
                    }
                }
            }
        });
    }

    private static void mark(Scene scene) {
        if (scene != null && scene.getRoot() != null) {
            scene.getRoot().getStyleClass().remove(OFF);
            if (!shown) {
                scene.getRoot().getStyleClass().add(OFF);
            }
        }
    }

    /** Takes the shadow off the popup's boxes and draws it under the popup, for as long as it shows. */
    private static void follow(PopupWindow popup) {
        List<Region> shadows = new ArrayList<>();
        Runnable[] place = new Runnable[1];
        InvalidationListener moved = o -> place[0].run();
        place[0] = () -> {
            Pane layer = layer(popup);
            List<Region> boxes = boxes(popup);
            while (shadows.size() < boxes.size()) {
                Region shadow = new Region();
                shadow.getStyleClass().add("popup-shadow");
                shadow.setManaged(false);
                shadow.setMouseTransparent(true);
                shadows.add(shadow);
            }
            for (int i = 0; i < shadows.size(); i++) {
                Region shadow = shadows.get(i);
                Region box = i < boxes.size() ? boxes.get(i) : null;
                Effect effect = box == null ? null : (Effect) box.getProperties().get(KEPT);
                if (layer == null || box == null || effect == null || !shown || !popup.isShowing()) {
                    remove(shadow);
                    continue;
                }
                Bounds screen = box.localToScreen(box.getLayoutBounds());
                if (screen == null) {
                    remove(shadow);
                    continue;
                }
                Point2D at = layer.screenToLocal(screen.getMinX(), screen.getMinY());
                if (at == null) {
                    remove(shadow);
                    continue;
                }
                shadow.setEffect(effect);
                shadow.setBackground(box.getBackground() == null ? Background.EMPTY : box.getBackground());
                shadow.resizeRelocate(at.getX(), at.getY(), screen.getWidth(), screen.getHeight());
                if (shadow.getParent() != layer) {
                    remove(shadow);
                    layer.getChildren().add(shadow);
                }
            }
        };
        strip(popup);
        place[0].run();
        Platform.runLater(() -> {
            strip(popup);
            place[0].run();
        });
        popup.xProperty().addListener(moved);
        popup.yProperty().addListener(moved);
        popup.widthProperty().addListener(moved);
        popup.heightProperty().addListener(moved);
        popup.showingProperty().addListener(new InvalidationListener() {
            @Override
            public void invalidated(javafx.beans.Observable o) {
                if (!popup.isShowing()) {
                    shadows.forEach(PopupShadows::remove);
                    popup.xProperty().removeListener(moved);
                    popup.yProperty().removeListener(moved);
                    popup.widthProperty().removeListener(moved);
                    popup.heightProperty().removeListener(moved);
                    popup.showingProperty().removeListener(this);
                }
            }
        });
    }

    /** The boxes of the popup that have a shadow of their own: it is kept, and taken off them. */
    private static void strip(PopupWindow popup) {
        for (Region box : boxes(popup)) {
            Effect effect = box.getEffect();
            if (effect != null && !box.getProperties().containsKey(KEPT)) {
                box.getProperties().put(KEPT, effect);
                String style = box.getStyle() == null ? "" : box.getStyle().strip();
                box.setStyle(style + (style.isEmpty() || style.endsWith(";") ? "" : ";") + "-fx-effect: null;");
            }
        }
    }

    /** The boxes the popup shows, its top ones and those inside a plain group around them. */
    private static List<Region> boxes(PopupWindow popup) {
        List<Region> boxes = new ArrayList<>();
        if (popup.getScene() == null || popup.getScene().getRoot() == null) {
            return boxes;
        }
        for (Node child : popup.getScene().getRoot().getChildrenUnmodifiable()) {
            if (child instanceof Region region) {
                boxes.add(region);
            } else if (child instanceof Parent group) {
                for (Node inner : group.getChildrenUnmodifiable()) {
                    if (inner instanceof Region region) {
                        boxes.add(region);
                    }
                }
            }
        }
        return boxes;
    }

    /** The root of the window the popup opens over, through the popups it opens from. */
    private static Pane layer(PopupWindow popup) {
        Window owner = popup.getOwnerWindow();
        while (owner instanceof PopupWindow parent) {
            owner = parent.getOwnerWindow();
        }
        if (owner == null || owner.getScene() == null || !(owner.getScene().getRoot() instanceof Pane pane)) {
            return null;
        }
        return pane;
    }

    private static void remove(Region shadow) {
        if (shadow.getParent() instanceof Pane parent) {
            parent.getChildren().remove(shadow);
        }
    }
}
