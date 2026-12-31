package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.lab.Samples;
import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The card menu creates the inner graph of a card that has none and opens the one it has; the
 * header has no maximize button. Only runs with: mvn test -Dcapture=true -Dtest=CardMenuTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class CardMenuTest {

    @Test
    void theMenuCreatesOrOpensTheInnerGraph() throws Exception {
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
                Map<String, CardData> cards = new HashMap<>();
                List<String> ids = new ArrayList<>(sample.cards().keySet());
                for (CardData c : sample.cards().values()) {
                    cards.put(c.id(), new CardData(c.id(), c.title(), c.stateColor(), c.progress(), c.weight(),
                            c.tasks(), c.details(), c.id().equals(ids.get(0)), c.showsProgress(), c.inError(),
                            false, c.look()));
                }
                List<String> opened = new ArrayList<>();
                view.setEditor(new GraphEditor() {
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
                        opened.add(cardId);
                    }
                });
                view.show(sample.graph(), cards, sample.pointNotes());
                view.settle();
                view.drawNow();
                for (String id : ids) {
                    String wanted = id.equals(ids.get(0)) ? "Abrir grafo interno" : "Criar grafo interno";
                    rightClick(view, id);
                    MenuItem item = menuItem(wanted);
                    if (item == null) {
                        throw new AssertionError("The menu of " + id + " has no " + wanted);
                    }
                    item.fire();
                    if (!opened.contains(id)) {
                        throw new AssertionError(wanted + " did not open the inner graph of " + id);
                    }
                    hideMenus();
                }
                stage.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private static void rightClick(GraphView view, String id) {
        Camera c = view.camera();
        GraphView.Visual visual = view.visuals.get(id);
        double x = c.screenX(visual.x);
        double y = c.screenY(visual.y);
        fire(view, MouseEvent.MOUSE_PRESSED, x, y);
        fire(view, MouseEvent.MOUSE_RELEASED, x, y);
    }

    private static void fire(GraphView view, EventType<MouseEvent> type, double x, double y) {
        Event.fireEvent(view.canvas(), new MouseEvent(type, x, y, x, y, MouseButton.SECONDARY, 1, false, false,
                false, false, false, false, true, false, false, false, null));
    }

    private static MenuItem menuItem(String text) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.isShowing()) {
                for (MenuItem item : menu.getItems()) {
                    if (text.equals(item.getText()) && item.isVisible()) {
                        return item;
                    }
                }
            }
        }
        return null;
    }

    private static void hideMenus() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof ContextMenu menu) {
                menu.hide();
            }
        }
    }
}
