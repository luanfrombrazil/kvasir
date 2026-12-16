package io.github.luanfrombrazil.secondbrain.graph.view;

import io.github.luanfrombrazil.secondbrain.graph.Edge;
import io.github.luanfrombrazil.secondbrain.graph.Graph;
import io.github.luanfrombrazil.secondbrain.graph.Node;
import io.github.luanfrombrazil.secondbrain.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Renaming types over the title where each shape draws it: on the ticket, right of its stub. */
class RenameFieldPlaceTest {

    @Test
    void theFieldOfANewActivityIsRightOfItsStub() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // The fonts of the app before any text is drawn, as the app does at its start.
                io.github.luanfrombrazil.secondbrain.ui.Fonts.load();
                CardData ticket = new CardData("ticket", "Novo card", Color.web("#b07d12"), 0, 0.6, List.of(), List.of(),
                        false, false, false, false, new Look.Task(null, false));
                for (double zoom : new double[]{1.4, 0.75}) {
                    double[] field = renameAt(ticket, zoom);
                    GraphView.Visual at = lastView.visuals.get("ticket");
                    double stubRight = lastView.camera().screenX(at.x - Node.WIDTH / 2 + 58);
                    if (field == null || field[0] < stubRight) {
                        throw new AssertionError("at zoom " + zoom + " the field starts at "
                                + (field == null ? "nowhere" : field[0]) + ", the stub ends at " + stubRight);
                    }
                }
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    private GraphView lastView;

    /** Where the field of the rename opens, {x, y, width}, with the camera at that zoom. */
    private double[] renameAt(CardData card, double zoom) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        lastView = view;
        view.stopAnimation();
        new Scene(view, 900, 500);
        view.resize(900, 500);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put(card.id(), card);
        view.show(new Graph(List.of(new Node(card.id(), null, null)), List.<Edge>of(), List.of()), cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(450, 250, zoom / view.camera().scale());
        GraphView.Visual at = view.visuals.get(card.id());
        view.camera().centerOn(at.x, at.y, 900, 500);
        view.camera().jumpToTarget();
        view.settle();
        view.drawNow();
        double[][] field = new double[1][];
        view.setEditor(new GraphEditor() {
            @Override
            public void createCardAt(double worldX, double worldY, double screenX, double screenY) {
            }

            @Override
            public void connect(String sourceId, String targetId) {
            }

            @Override
            public void cardSelected(String id) {
            }

            @Override
            public void ghostClicked(String cardId, String title, double screenX, double screenY) {
            }

            @Override
            public void elementClicked(String elementId) {
            }

            @Override
            public void filesDropped(String cardId, List<java.nio.file.Path> files, double worldX, double worldY) {
            }

            @Override
            public void openCard(String id) {
            }

            @Override
            public void renameCard(String id, double x, double y, double width) {
                field[0] = new double[]{x, y, width};
            }
        });
        view.rename(card.id());
        return field[0];
    }
}
