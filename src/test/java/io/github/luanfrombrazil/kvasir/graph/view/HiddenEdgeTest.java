package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A right click finds only an arrow or a link that is drawn (N-21): a hidden one is never under the mouse. */
class HiddenEdgeTest {

    @Test
    void aLinkNotDrawnIsNotUnderTheMouse() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
                view.stopAnimation();
                new Scene(view, 1200, 700);
                view.resize(1200, 700);
                view.layout();
                Map<String, CardData> cards = new LinkedHashMap<>();
                for (String id : List.of("a", "b")) {
                    cards.put(id, new CardData(id, id, Color.GRAY, 0, 0.5, List.of(), List.of(), false, false, false, false));
                }
                view.show(new Graph(List.of(new Node("a", null, new Point(0, 0)), new Node("b", null, new Point(0, 600))),
                        List.of(), List.of(new Edge("a", "b"))), cards, List.of());
                view.settle();
                view.camera().centerOn(0, 300, 1200, 700);
                view.camera().jumpToTarget();
                GraphView.Visual a = view.visuals.get("a");
                GraphView.Visual b = view.visuals.get("b");
                double x = view.camera().screenX((a.x + b.x) / 2);
                double y = view.camera().screenY((a.y + b.y) / 2);
                assertArrayEquals(new String[]{"0", "a", "b"}, view.edgeAt(x, y), "the link drawn is under the mouse");
                view.setShowLinks(false);
                assertNull(view.edgeAt(x, y), "a link hidden in the view menu was found under the mouse");
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(30, TimeUnit.SECONDS);
    }
}
