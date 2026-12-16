package io.github.luanfrombrazil.secondbrain.graph.view;

import io.github.luanfrombrazil.secondbrain.graph.layout.dependency.DependencyLayout;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.ScrollEvent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Shift and the wheel move the view sideways, Ctrl and the wheel up and down, the wheel alone zooms; the keys can change. */
class ScrollPanTest {

    @Test
    void shiftAndCtrlWithTheWheelMoveTheCamera() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
                view.stopAnimation();
                new Scene(view, 800, 600);
                double scale = view.camera().scale();
                double x = view.camera().screenX(0);
                double y = view.camera().screenY(0);
                scroll(view, true, false, 0, -40);
                assertEquals(x - 40, view.camera().screenX(0), 0.01, "Shift and the wheel down move to the right");
                assertEquals(y, view.camera().screenY(0), 0.01);
                scroll(view, true, false, -30, 0);
                assertEquals(x - 70, view.camera().screenX(0), 0.01, "a sideways turn with Shift");
                scroll(view, false, true, 0, -40);
                assertEquals(y - 40, view.camera().screenY(0), 0.01, "Ctrl and the wheel down move down");
                assertEquals(scale, view.camera().scale(), 1e-9, "the camera zoomed");
                // Alt chosen for the sideways move: Shift gives way, and Ctrl still moves up and down.
                WheelKeys.setHorizontal(WheelKeys.Key.ALT);
                double before = view.camera().screenX(0);
                scroll(view, true, false, 0, -40);
                assertEquals(before, view.camera().screenX(0), 0.01, "Shift still moves sideways");
                Event.fireEvent(view.canvas(), new ScrollEvent(ScrollEvent.SCROLL, 400, 300, 400, 300, false, false, true,
                        false, false, false, 0, -40, 0, -40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                assertEquals(before - 40, view.camera().screenX(0), 0.01, "Alt does not move sideways");
                WheelKeys.setVertical(WheelKeys.Key.ALT);
                assertEquals(WheelKeys.Key.CTRL, WheelKeys.horizontal(), "the two moves trade their keys");
                WheelKeys.load(WheelKeys.toData());
                assertEquals(WheelKeys.Key.ALT, WheelKeys.vertical());
                WheelKeys.load(null);
                assertEquals(WheelKeys.Key.SHIFT, WheelKeys.horizontal());
                assertEquals(WheelKeys.Key.CTRL, WheelKeys.vertical());
                assertEquals(WheelKeys.Key.NONE, WheelKeys.zoom());
                // Zoom on Ctrl: the wheel alone moves up and down, as in a page.
                WheelKeys.setZoom(WheelKeys.Key.CTRL);
                assertEquals(WheelKeys.Key.NONE, WheelKeys.vertical());
                double top = view.camera().screenY(0);
                double size = view.camera().scale();
                scroll(view, false, false, 0, -40);
                assertEquals(top - 40, view.camera().screenY(0), 0.01, "the wheel alone moves down");
                assertEquals(size, view.camera().scale(), 1e-9);
                double still = view.camera().screenY(0);
                scroll(view, false, true, 0, -40);
                assertEquals(still, view.camera().screenY(0), 0.01, "Ctrl no longer moves");
                assertEquals(WheelKeys.Action.ZOOM, WheelKeys.action(new ScrollEvent(ScrollEvent.SCROLL, 400, 300, 400, 300,
                        false, true, false, false, false, false, 0, -40, 0, -40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null)), "Ctrl and the wheel zoom");
                // A file from before the zoom had its key: both moves keep theirs, and the zoom is the wheel alone.
                WheelKeys.load(java.util.Map.of("horizontal", "ALT", "vertical", "NONE"));
                assertEquals(WheelKeys.Key.NONE, WheelKeys.zoom());
                assertEquals(WheelKeys.Key.ALT, WheelKeys.horizontal());
                assertEquals(WheelKeys.Key.SHIFT, WheelKeys.vertical(), "a free key, not the wheel alone");
                WheelKeys.load(null);
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void scroll(GraphView view, boolean shift, boolean control, double deltaX, double deltaY) {
        Event.fireEvent(view.canvas(), new ScrollEvent(ScrollEvent.SCROLL, 400, 300, 400, 300, shift, control, false,
                false, false, false, deltaX, deltaY, deltaX, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }
}
