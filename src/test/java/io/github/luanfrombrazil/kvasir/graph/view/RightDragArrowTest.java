package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.lab.Samples;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * A right drag draws its arrow only once the mouse is out of the card and a little past its edge; before
 * that, letting go opens the menu of the card, and coming back after the arrow showed makes nothing.
 * Only runs with: mvn test -Dcapture=true -Dtest=RightDragArrowTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class RightDragArrowTest {

    @Test
    void theArrowWaitsForTheMouseToLeaveTheCard() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
                view.stopAnimation();
                Stage stage = new Stage();
                stage.setScene(new Scene(view, 1200, 800));
                stage.show();
                Samples.Sample sample = Samples.generate(2);
                List<String> ids = new ArrayList<>(sample.cards().keySet());
                List<String> links = new ArrayList<>();
                view.setEditor(new Recorder(links));
                view.show(sample.graph(), sample.cards(), sample.pointNotes());
                view.settle();
                view.drawNow();
                Camera c = view.camera();
                String a = ids.get(0);
                String b = ids.get(1);
                GraphView.Visual from = view.visuals.get(a);
                double x = c.screenX(from.x);
                double y = c.screenY(from.y);
                double edge = c.screenX(from.x + Node.WIDTH / 2);
                double top = c.screenY(from.y - Node.HEIGHT / 2);

                // Inside the card, and just past its edge: no arrow, and letting go is a right click.
                fire(view, MouseEvent.MOUSE_PRESSED, x, y);
                fire(view, MouseEvent.MOUSE_DRAGGED, x + 20, y + 5);
                check(!view.linking, "the arrow showed inside the card");
                fire(view, MouseEvent.MOUSE_DRAGGED, edge + GraphView.LINK_MARGIN - 4, y);
                check(!view.linking, "the arrow showed in the margin of the card");
                fire(view, MouseEvent.MOUSE_RELEASED, edge + GraphView.LINK_MARGIN - 4, y);
                check(menuShowing(), "letting go near the card did not open its menu");
                check(links.isEmpty(), "letting go near the card made a link");
                hideMenus();

                // Out of the card the arrow shows; back on it the arrow goes, and letting go makes nothing.
                double outY = top - GraphView.LINK_MARGIN - 30;
                fire(view, MouseEvent.MOUSE_PRESSED, x, y);
                fire(view, MouseEvent.MOUSE_DRAGGED, x, outY);
                check(view.linking, "the arrow did not show out of the card");
                fire(view, MouseEvent.MOUSE_DRAGGED, x + 10, y);
                check(!view.linking, "the arrow stayed back on the card");
                fire(view, MouseEvent.MOUSE_RELEASED, x + 10, y);
                check(!menuShowing(), "coming back to the card opened its menu");
                check(links.isEmpty(), "coming back to the card made a link");

                // Out of the card and onto another one: the link is made.
                GraphView.Visual to = view.visuals.get(b);
                fire(view, MouseEvent.MOUSE_PRESSED, x, y);
                fire(view, MouseEvent.MOUSE_DRAGGED, x, outY);
                fire(view, MouseEvent.MOUSE_DRAGGED, c.screenX(to.x), c.screenY(to.y));
                check(view.linking && b.equals(view.dropTarget), "the other card is not the target");
                fire(view, MouseEvent.MOUSE_RELEASED, c.screenX(to.x), c.screenY(to.y));
                check(links.equals(List.of(a + ">" + b)), "the link was not made: " + links);
                check(!view.linking, "the arrow stayed after letting go");
                stage.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static void fire(GraphView view, EventType<MouseEvent> type, double x, double y) {
        Event.fireEvent(view.canvas(), new MouseEvent(type, x, y, x, y, MouseButton.SECONDARY, 1, false, false,
                false, false, false, false, true, false, false, false, null));
    }

    private static boolean menuShowing() {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.isShowing()) {
                return true;
            }
        }
        return false;
    }

    private static void hideMenus() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof ContextMenu menu) {
                menu.hide();
            }
        }
    }

    private record Recorder(List<String> links) implements GraphEditor {
        @Override
        public void createCardAt(double worldX, double worldY, double screenX, double screenY) {
        }

        @Override
        public void ghostClicked(String cardId, String title, double screenX, double screenY) {
        }

        @Override
        public void filesDropped(String cardId, List<java.nio.file.Path> files, double worldX, double worldY) {
        }

        @Override
        public void connect(String sourceId, String targetId) {
            links.add(sourceId + ">" + targetId);
        }

        @Override
        public void cardSelected(String id) {
        }

        @Override
        public void elementClicked(String elementId) {
        }

        @Override
        public void openCard(String id) {
        }

        @Override
        public void openInnerGraph(String cardId) {
        }
    }
}
