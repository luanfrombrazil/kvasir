package io.github.luanfrombrazil.kvasir.ui;

import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;

/**
 * A popup drawn inside the window that opens it, over everything else, instead of in a window of
 * its own. Its shadow is drawn by the window too, so it looks the same everywhere: a transparent
 * window of its own shows as a grey box under XWayland. A click outside it or Esc closes it, as
 * the other menus of the window.
 */
public final class ScenePopup {

    private static final double MARGIN = 4;

    private final Parent content;
    private final Group layer;
    private Scene scene;
    private Pane root;
    private Node opener;
    private double anchorX;
    private double anchorY;
    private boolean growLeft;

    private final EventHandler<MouseEvent> press = this::pressed;
    private final EventHandler<KeyEvent> key = e -> {
        if (e.getCode() == KeyCode.ESCAPE) {
            hide();
            e.consume();
        }
    };
    private final ChangeListener<Number> resized = (seen, before, now) -> hide();

    /** @param content the box shown; the group around it gives it its preferred size */
    public ScenePopup(Parent content) {
        this.content = content;
        layer = new Group(content);
        layer.setManaged(false);
        content.layoutBoundsProperty().addListener((seen, before, now) -> place());
    }

    public boolean isShowing() {
        return root != null;
    }

    /**
     * Shows the box with its bottom corner at the point of the scene: its bottom left, or its
     * bottom right when it grows to the left. It moves in to stay inside the window.
     */
    public void show(Node from, double x, double y, boolean toLeft) {
        hide();
        Scene at = from.getScene();
        if (at == null || !(at.getRoot() instanceof Pane pane)) {
            return;
        }
        scene = at;
        root = pane;
        opener = from;
        anchorX = x;
        anchorY = y;
        growLeft = toLeft;
        root.getChildren().add(layer);
        layer.applyCss();
        layer.layout();
        place();
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, press);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, key);
        scene.widthProperty().addListener(resized);
        scene.heightProperty().addListener(resized);
    }

    public void hide() {
        if (root == null) {
            return;
        }
        root.getChildren().remove(layer);
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, press);
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, key);
        scene.widthProperty().removeListener(resized);
        scene.heightProperty().removeListener(resized);
        root = null;
        scene = null;
        opener = null;
    }

    private void place() {
        if (root == null) {
            return;
        }
        // The box itself, without its shadow, as a window of its own would be placed.
        var box = content.getLayoutBounds();
        double width = box.getWidth();
        double height = box.getHeight();
        double left = growLeft ? anchorX - width : anchorX;
        double top = anchorY - height;
        left = Math.max(MARGIN, Math.min(left, scene.getWidth() - width - MARGIN));
        top = Math.max(MARGIN, Math.min(top, scene.getHeight() - height - MARGIN));
        layer.setLayoutX(left);
        layer.setLayoutY(top);
    }

    private void pressed(MouseEvent e) {
        if (inside(e.getTarget(), layer)) {
            return;
        }
        // A press on the button that opened it only closes it, instead of opening it again.
        boolean onOpener = inside(e.getTarget(), opener);
        hide();
        if (onOpener) {
            e.consume();
        }
    }

    private static boolean inside(Object target, Node node) {
        if (!(target instanceof Node at) || node == null) {
            return false;
        }
        for (Node each = at; each != null; each = each.getParent()) {
            if (each == node) {
                return true;
            }
        }
        return false;
    }
}
